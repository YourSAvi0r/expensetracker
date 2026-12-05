package com.expensetracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Makes "create" requests safe to retry.
 *
 * The desktop app uploads offline changes with POST. If the connection drops after the server saved the
 * item but before the app received the answer, the app must send the same request again. Without protection
 * that would create the item twice. The app therefore sends a random {@code Idempotency-Key} header that stays
 * the same for every retry of one change. The first time a key is seen the request runs normally and its
 * successful answer is remembered for 24 hours; a repeat with the same key (same user, same address) gets the
 * remembered answer back and nothing is saved again. The reply then carries {@code Idempotent-Replay: true}.
 *
 * Rules:
 *  - only POST requests under /api/ (not /api/auth/) from a logged-in user, and only when the header is present
 *    and looks like a normal key (8 to 100 letters, digits, dot, dash, underscore or colon). Everything else
 *    passes through untouched, so the website behaves exactly as before.
 *  - only successful (2xx) answers up to 64 KB are remembered; errors are not, so a corrected retry can succeed.
 *  - two simultaneous requests with the same key run one after the other, so the second one is a replay.
 *  - the memory is a small in-process list (2000 entries, oldest dropped first). It is cleared when the server
 *    restarts, which is fine: it only has to cover the few seconds or minutes of a retry.
 *
 * Must run AFTER SessionAuthenticationFilter, because it needs to know who the user is.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "Idempotency-Key";
    public static final String REPLAY_HEADER = "Idempotent-Replay";

    private static final long TTL_MILLIS = 24L * 60 * 60 * 1000;
    private static final int MAX_ENTRIES = 2000;
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final Pattern KEY_FORMAT = Pattern.compile("[A-Za-z0-9_.:-]{8,100}");

    private record Stored(int status, String contentType, byte[] body, long createdAt) {
    }

    /** One lock per key that is currently being processed; removed again when nobody uses it. */
    private static final class Gate {
        final ReentrantLock lock = new ReentrantLock();
        int users;
    }

    private final LongSupplier clock;
    private final Map<String, Stored> remembered = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Stored> eldest) {
            return size() > MAX_ENTRIES;
        }
    };
    private final Map<String, Gate> gates = new HashMap<>();

    public IdempotencyFilter() {
        this(System::currentTimeMillis);
    }

    IdempotencyFilter(LongSupplier clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String key = request.getHeader(HEADER_NAME);
        String uri = request.getRequestURI();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (!"POST".equals(request.getMethod())
                || key == null || !KEY_FORMAT.matcher(key).matches()
                || !uri.startsWith("/api/") || uri.startsWith("/api/auth/")
                || auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser user)) {
            filterChain.doFilter(request, response);
            return;
        }

        String query = request.getQueryString();
        String id = user.userId() + "|" + uri + (query == null ? "" : "?" + query) + "|" + key;

        Gate gate = enter(id);
        gate.lock.lock();
        try {
            Stored hit = lookup(id);
            if (hit != null) {
                replay(response, hit);
                return;
            }
            ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
            try {
                filterChain.doFilter(request, wrapped);
                int status = wrapped.getStatus();
                byte[] body = wrapped.getContentAsByteArray();
                if (status >= 200 && status < 300 && body.length <= MAX_BODY_BYTES) {
                    remember(id, new Stored(status, wrapped.getContentType(), body, clock.getAsLong()));
                }
            } finally {
                wrapped.copyBodyToResponse();
            }
        } finally {
            gate.lock.unlock();
            leave(id, gate);
        }
    }

    private void replay(HttpServletResponse response, Stored hit) throws IOException {
        response.setStatus(hit.status());
        if (hit.contentType() != null) {
            response.setContentType(hit.contentType());
        }
        response.setHeader(REPLAY_HEADER, "true");
        response.setContentLength(hit.body().length);
        if (hit.body().length > 0) {
            response.getOutputStream().write(hit.body());
        }
        response.flushBuffer();
    }

    private Stored lookup(String id) {
        synchronized (remembered) {
            Stored stored = remembered.get(id);
            if (stored != null && clock.getAsLong() - stored.createdAt() > TTL_MILLIS) {
                remembered.remove(id);
                return null;
            }
            return stored;
        }
    }

    private void remember(String id, Stored stored) {
        synchronized (remembered) {
            remembered.put(id, stored);
        }
    }

    private Gate enter(String id) {
        synchronized (gates) {
            Gate gate = gates.computeIfAbsent(id, k -> new Gate());
            gate.users++;
            return gate;
        }
    }

    private void leave(String id, Gate gate) {
        synchronized (gates) {
            gate.users--;
            if (gate.users == 0) {
                gates.remove(id);
            }
        }
    }
}
