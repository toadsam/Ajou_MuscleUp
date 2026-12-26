package com.ajou.muscleup.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JWT 서명 비밀값 검사.
 * 운영 설정에 공개된 기본값(change-me-…)이 있어서, 환경변수가 빠지면 누구나 토큰을 만들 수 있었다.
 * 기본값을 없앴고, 그 값이 직접 들어와도 서버가 켜지지 않아야 한다.
 */
class JwtUtilSecretTest {

    private static final long ACCESS_MS = 900_000L;
    private static final long REFRESH_MS = 7_776_000_000L;

    @Test
    void 비밀값이_없으면_만들지_못한다() {
        assertThatThrownBy(() -> new JwtUtil(null, ACCESS_MS, REFRESH_MS))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 서른두_자보다_짧으면_만들지_못한다() {
        assertThatThrownBy(() -> new JwtUtil("short-secret", ACCESS_MS, REFRESH_MS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }

    @Test
    void 자리표시_값은_길어도_받지_않는다() {
        // 예전 기본값과 같은 모양(45자). 길이 검사는 통과하지만 거부해야 한다.
        String placeholder = "change-me-" + "x".repeat(35);
        assertThat(placeholder).hasSize(45);

        assertThatThrownBy(() -> new JwtUtil(placeholder, ACCESS_MS, REFRESH_MS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("placeholder");
        assertThatThrownBy(() -> new JwtUtil("  CHANGE-ME-" + "x".repeat(35), ACCESS_MS, REFRESH_MS))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 제대로_된_값이면_토큰을_만들고_읽는다() {
        JwtUtil jwt = new JwtUtil("k".repeat(48), ACCESS_MS, REFRESH_MS);

        String token = jwt.generateAccessToken("someone@example.com", "ROLE_USER");

        assertThat(jwt.validateToken(token)).isTrue();
        assertThat(jwt.getEmailFromToken(token)).isEqualTo("someone@example.com");
        assertThat(jwt.getRoleFromToken(token)).isEqualTo("ROLE_USER");
    }

    @Test
    void 운영_설정에는_비밀값_기본값이_없다() throws IOException {
        Properties prod = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"));

        // ${JWT_SECRET:무언가} 처럼 기본값을 다시 넣으면 여기서 걸린다.
        assertThat(prod.getProperty("jwt.secret")).isEqualTo("${JWT_SECRET}");
    }

    @Test
    void 운영_설정은_환경변수가_없으면_값을_못_만든다() throws IOException {
        Properties prod = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"));
        // 이 PC 나 CI 의 환경변수와 섞이지 않게, 운영 설정의 그 한 줄만 가진 빈 환경에서 푼다.
        MockEnvironment env = new MockEnvironment().withProperty("jwt.secret", prod.getProperty("jwt.secret"));

        assertThatThrownBy(() -> env.getRequiredProperty("jwt.secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
