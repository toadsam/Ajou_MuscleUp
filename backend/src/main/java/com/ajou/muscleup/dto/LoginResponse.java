package com.ajou.muscleup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
public class LoginResponse {
    @Schema(description = "액세스 토큰. 예전 화면용으로 남은 값 — 같은 값이 httpOnly 쿠키로 오므로 화면은 저장하지 않는다")
    private final String token;
    private final String email;
    private final String nickname;
    private final String role;
    @Schema(description = "항상 null. 리프레시 토큰은 쿠키로만 준다")
    private final String refreshToken;

    public LoginResponse(String token, String email, String nickname, String role) {
        this(token, email, nickname, role, null);
    }

    public LoginResponse(String token, String email, String nickname, String role, String refreshToken) {
        this.token = token;
        this.email = email;
        this.nickname = nickname;
        this.role = role;
        this.refreshToken = refreshToken;
    }
}
