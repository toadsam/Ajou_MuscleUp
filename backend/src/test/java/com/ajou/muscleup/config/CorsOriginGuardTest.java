package com.ajou.muscleup.config;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.CorsFilter;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CORS 설정이 "다른 사이트가 시킨 요청"을 컨트롤러에 닿기 전에 거부하는지 본다.
 *
 * 로그인을 쿠키로 확인하므로, 다른 사이트가 사용자 브라우저로 요청을 보내게 하는 공격(CSRF)을 막아야 한다.
 * 방어는 쿠키 SameSite=Lax 와 이 거부, 두 겹이다. Spring 의 CSRF 토큰은 꺼져 있다(SecurityConfig).
 * 여기가 깨지면 CORS 설정이 느슨해진 것이다. 테스트를 고치지 말고 설정을 되돌린다.
 */
class CorsOriginGuardTest {

    private static final String ALLOWED = "https://musclehub.co.kr";

    private final CorsFilter filter = new CorsFilter(
            new CorsConfig().corsConfigurationSource(List.of(ALLOWED, "https://www.musclehub.co.kr/")));

    private record Result(int status, boolean reachedController) {}

    private Result send(String method, String origin) throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/auth/withdraw");
        request.setScheme("https");
        request.setServerName("api.musclehub.co.kr");
        request.setServerPort(443);
        if (origin != null) request.addHeader("Origin", origin);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        // 필터가 다음 단계로 넘겼으면 chain 에 요청이 남는다.
        return new Result(response.getStatus(), chain.getRequest() != null);
    }

    @Test
    void 다른_사이트가_시킨_쓰기_요청은_거부한다() throws Exception {
        for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
            Result r = send(method, "https://evil.example");

            assertThat(r.status()).as(method).isEqualTo(403);
            assertThat(r.reachedController()).as(method).isFalse();
        }
    }

    @Test
    void 비슷하게_생긴_주소도_거부한다() throws Exception {
        for (String origin : List.of(
                "https://musclehub.co.kr.evil.example",
                "https://evil-musclehub.co.kr",
                "http://musclehub.co.kr",
                "https://musclehub.co.kr:8443",
                "null")) {
            Result r = send("POST", origin);

            assertThat(r.status()).as(origin).isEqualTo(403);
            assertThat(r.reachedController()).as(origin).isFalse();
        }
    }

    @Test
    void 우리_화면이_보낸_요청은_통과한다() throws Exception {
        Result apex = send("POST", ALLOWED);
        // 설정에 끝 슬래시가 붙어 있어도 같은 출처로 본다.
        Result www = send("POST", "https://www.musclehub.co.kr");

        assertThat(apex.reachedController()).isTrue();
        assertThat(www.reachedController()).isTrue();
    }

    @Test
    void 브라우저가_아닌_호출은_통과한다() throws Exception {
        // Origin 이 없는 요청(서버끼리, curl)에는 사용자의 쿠키가 자동으로 붙지 않는다.
        Result r = send("POST", null);

        assertThat(r.reachedController()).isTrue();
    }

    @Test
    void 허용_목록에_별표를_넣으면_서버가_켜지지_않는다() {
        assertThatThrownBy(() -> new CorsConfig().corsConfigurationSource(List.of("https://*.musclehub.co.kr")))
                .isInstanceOf(IllegalStateException.class);
    }
}
