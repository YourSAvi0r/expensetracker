package com.expensetracker.dto;

/**
 * The signed-in user as the browser may see it. It deliberately has NO password, hash, token or
 * internal id: the frontend never needs them, and anything not returned cannot leak.
 */
public record AuthUserResponse(String fullName, String username, String email) {
}
