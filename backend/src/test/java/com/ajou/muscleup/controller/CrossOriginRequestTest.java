package com.ajou.muscleup.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 실제 보안 설정에 CORS 거부가 걸려 있는지 본다(규칙 자체는 CorsOriginGuardTest).
 * 로그인한 사용자의 요청이어도 다른 사이트가 시킨 것이면 컨트롤러에 닿지 않아야 한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CrossOriginRequestTest {

    /** 테스트 프로필에는 cors.allowed-origins 가 없어 CorsConfig 의 기본값을 쓴다. */
    private static final String ALLOWED = "http://localhost:5173";

    @Autowired
    MockMvc mvc;

    @Test
    void loggedInUserRequestFromAnotherSiteIsRejected() throws Exception {
        mvc.perform(delete("/api/friends/1").with(user("member@test.local").roles("USER"))
                        .header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Invalid CORS request"));
    }

    @Test
    void logoutFromAnotherSiteIsRejected() throws Exception {
        mvc.perform(post("/api/auth/logout").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(content().string("Invalid CORS request"));
    }

    @Test
    void logoutFromOurScreenPasses() throws Exception {
        mvc.perform(post("/api/auth/logout").header("Origin", ALLOWED))
                .andExpect(status().isOk());
    }

    @Test
    void requestWithoutOriginPasses() throws Exception {
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk());
    }
}
