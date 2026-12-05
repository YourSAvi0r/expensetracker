package com.expensetracker.security;

/**
 * "Who is making this request?" Created by SessionAuthenticationFilter ONLY from a valid session cookie,
 * and available in any controller with:   @AuthenticationPrincipal AuthenticatedUser me
 *
 * GOLDEN RULE of this project: every query for personal data uses me.userId(). A user id coming from the
 * browser (URL, JSON or query string) is NEVER trusted.
 */
public record AuthenticatedUser(Integer userId, String username, String fullName, Long sessionId) {
}
