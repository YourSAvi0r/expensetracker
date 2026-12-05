package com.expensetracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * CSRF protection. CSRF = an evil website making YOUR browser send a request to our API with YOUR login
 * cookie attached. Defences used together:
 *  1. the cookie is SameSite (browsers do not attach it to requests started by other sites);
 *  2. CORS only allows our own frontend address;
 *  3. THIS filter: every request that changes data (POST, PUT, PATCH, DELETE) must carry the header
 *     "X-Requested-With". A web page on another site cannot add a custom header without the browser first
 *     asking our CORS rules for permission, and those rules say no.
 * The frontend adds the header to every fetch() call; in Postman add it by hand (value: anything).
 */
public class CsrfHeaderFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Requested-With";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        boolean changesData = !SAFE_METHODS.contains(request.getMethod());
        String header = request.getHeader(HEADER_NAME);
        if (changesData && (header == null || header.isBlank())) {
            JsonErrorWriter.write(response, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                    "Missing required header " + HEADER_NAME + ".");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
