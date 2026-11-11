package com.creactiva.iatutoreduadmin.identity.adapter.in.web;

import com.creactiva.iatutoreduadmin.identity.application.AuthService;

public record AuthResponse(String accessToken, String tokenType, long expiresIn,
                           UserProfileResponse user) {
    public static AuthResponse from(AuthService.AuthResult result) {
        return new AuthResponse(result.token().value(), "Bearer", result.token().expiresInSeconds(),
                UserProfileResponse.from(result.account()));
    }
}
