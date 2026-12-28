package com.ajou.muscleup.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 문서(OpenAPI)의 머리말과 공통 규칙.
 *
 * 문서 본문은 springdoc 이 컨트롤러를 읽어 만든다. 여기에는 API 마다 되풀이하지 않을 것만 적는다:
 * 제목 · 설명, 그리고 "로그인은 accessToken 쿠키로 확인한다"는 인증 방식.
 * 문서가 꺼져 있으면(기본값, 운영) 이 설정도 만들지 않는다.
 */
@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class OpenApiConfig {

    static final String COOKIE_AUTH = "cookieAuth";

    @Bean
    public OpenAPI muscleUpOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("득근득근 API")
                        .version("v1")
                        .description("""
                                득근득근(Ajou MuscleUp) 백엔드 API 목록. 컨트롤러 코드에서 자동으로 만들어진다.

                                - 로그인: accessToken 쿠키(httpOnly)로 확인한다. 같은 브라우저에서 화면(localhost:5173)에 \
                                로그인해 두면 여기서 "Try it out" 을 눌러도 쿠키가 같이 간다.
                                - 자물쇠 표시는 모든 API 에 붙는다. 로그인 없이 열리는 API(로그인 · 공개 공유 카드 등)는 \
                                SecurityConfig 의 permitAll 목록이 기준이다.
                                - 오류: 401 로그인 필요, 403 권한 없음, 409 중복 요청.
                                """))
                .components(new Components().addSecuritySchemes(COOKIE_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.COOKIE)
                        .name("accessToken")))
                .addSecurityItem(new SecurityRequirement().addList(COOKIE_AUTH));
    }
}
