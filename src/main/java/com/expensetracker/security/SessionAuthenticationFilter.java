package com.expensetracker.security;

import com.expensetracker.service.SessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Runs on every request BEFORE the controller. If the request carries a valid login cookie it tells
 * Spring Security who the user is. If there is no cookie, or it is unknown or expired, it does nothing
 * and Spring Security answers 401 later for protected URLs.
 *
 * This object is created with "new" inside SecurityConfig (not as a @Component) on purpose; otherwise
 * Spring Boot would also register it a second time as a general servlet filter.
 */
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    private static final List<SimpleGrantedAuthority> USER_ROLE = List.of(new SimpleGrantedAuthority("ROLE_USER"));

    private final SessionService sessionService;
    private final SessionCookieManager cookies;

    public SessionAuthenticationFilter(SessionService sessionService, SessionCookieManager cookies) {
        this.sessionService = sessionService;
        this.cookies = cookies;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = cookies.read(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            sessionService.authenticate(token).ifPresent(user -> {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(user, null, USER_ROLE);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }
        filterChain.doFilter(request, response);
    }
}
