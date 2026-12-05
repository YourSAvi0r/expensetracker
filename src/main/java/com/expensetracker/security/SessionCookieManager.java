package com.expensetracker.security;

import com.expensetracker.config.AuthProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Creates, clears and reads the login cookie. Its flags are what make browser login safe:
 *  HttpOnly  = JavaScript on the page cannot read it (protects against stolen sessions via XSS);
 *  Secure    = only sent over HTTPS (switched on with COOKIE_SECURE=true);
 *  SameSite  = not sent on requests started by other websites (protects against CSRF).
 */
@Component
public class SessionCookieManager {

    private final AuthProperties props;

    public SessionCookieManager(AuthProperties props) {
        this.props = props;
    }

    /** maxAge null = a "session cookie" that the browser forgets when it is closed. */
    public ResponseCookie create(String token, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = base(token);
        if (maxAge != null) {
            builder.maxAge(maxAge);
        }
        return builder.build();
    }

    /** A cookie with the same name and an age of 0 makes the browser delete it. */
    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    public void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /** The raw token from the request, or null when there is no login cookie. */
    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (props.getCookieName().equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(props.getCookieName(), value)
                .httpOnly(true)
                .secure(props.isCookieSecure())
                .sameSite(props.getCookieSameSite())
                .path("/");
    }
}
