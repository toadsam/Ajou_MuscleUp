package com.ajou.muscleup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
public class AccessTokenResponse {
    @Schema(description = "accessToken 과 같은 값(예전 화면용)")
    private final String token;
    @Schema(description = "새 액세스 토큰. 같은 값이 httpOnly 쿠키로 오므로 화면은 저장하지 않는다")
    private final String accessToken;
    @Schema(description = "항상 null. 리프레시 토큰은 쿠키로만 준다")
    private final String refreshToken;

    public AccessTokenResponse(String accessToken) {
        this(accessToken, null);
    }

    public AccessTokenResponse(String accessToken, String refreshToken) {
        this.token = accessToken;
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
    }
}
