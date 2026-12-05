package com.expensetracker.controller;

import com.expensetracker.dto.AuthUserResponse;
import com.expensetracker.dto.LoginRequest;
import com.expensetracker.dto.MessageResponse;
import com.expensetracker.dto.RegisterRequest;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.security.SessionCookieManager;
import com.expensetracker.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints. A controller only handles HTTP (read the JSON, set the cookie, choose the
 * status code); the real work is in AuthService.
 *
 *   POST /api/auth/register   create account and sign in      -> 201 + cookie
 *   POST /api/auth/login      sign in                          -> 200 + cookie
 *   POST /api/auth/logout     end the session                  -> 200, cookie removed
 *   GET  /api/auth/me         who is signed in?                -> 200, or 401 when not signed in
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionCookieManager cookies;

    public AuthController(AuthService authService, SessionCookieManager cookies) {
        this.authService = authService;
        this.cookies = cookies;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request,
                                                     HttpServletRequest httpRequest,
                                                     HttpServletResponse httpResponse) {
        AuthService.AuthResult result = authService.register(request, httpRequest.getRemoteAddr(),
                httpRequest.getHeader("User-Agent"));
        cookies.add(httpResponse, cookies.create(result.session().token(), result.session().cookieMaxAge()));
        return ResponseEntity.status(HttpStatus.CREATED).body(result.user());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthUserResponse> login(@Valid @RequestBody LoginRequest request,
                                                  HttpServletRequest httpRequest,
                                                  HttpServletResponse httpResponse) {
        AuthService.AuthResult result = authService.login(request, httpRequest.getRemoteAddr(),
                httpRequest.getHeader("User-Agent"));
        cookies.add(httpResponse, cookies.create(result.session().token(), result.session().cookieMaxAge()));
        return ResponseEntity.ok(result.user());
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        authService.logout(cookies.read(httpRequest));
        cookies.add(httpResponse, cookies.clear());
        return ResponseEntity.ok(new MessageResponse("Logged out."));
    }

    /** "me" comes from the validated session cookie. The browser cannot ask for anybody else's data. */
    @GetMapping("/me")
    public AuthUserResponse me(@AuthenticationPrincipal AuthenticatedUser me) {
        return authService.currentUser(me.userId());
    }
}
