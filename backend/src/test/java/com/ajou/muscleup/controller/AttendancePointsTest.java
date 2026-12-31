package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 출석 점수 규칙(#94): 기본 7 + 운동 종류 수 + 사진 1 + 연속 출석 보너스.
 * 강도 · 메모는 받아서 저장하지만 점수에는 넣지 않는다. 사용자마다 첫 출석이라 연속 보너스는 0 이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AttendancePointsTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    private User save(String email) {
        return users.save(User.builder().name(email).email(email).password("x").role("ROLE_USER")
                .nickname(email.substring(0, 8)).createdAt(LocalDateTime.now()).build());
    }

    private static RequestPostProcessor as(User u) {
        return authentication(new UsernamePasswordAuthenticationToken(u.getEmail(), null, List.of(new SimpleGrantedAuthority(u.getRole()))));
    }

    /** 새 사용자로 오늘 출석을 저장하고 응답 본문을 돌려준다. */
    private String checkIn(String email, String body) throws Exception {
        return mvc.perform(post("/api/attendance/today").with(as(save(email)))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static int exp(String body) {
        return JsonPath.read(body, "$.expEarned");
    }

    @Test
    void 운동만_체크하면_기본_7점() throws Exception {
        assertThat(exp(checkIn("ap1-base@test.local", "{\"didWorkout\":true}"))).isEqualTo(7);
    }

    @Test
    void 운동_종류는_하나에_1점씩() throws Exception {
        assertThat(exp(checkIn("ap2-type@test.local", "{\"didWorkout\":true,\"workoutTypes\":[\"weight\",\"cardio\"]}")))
                .isEqualTo(9);
    }

    @Test
    void 사진이_있으면_1점() throws Exception {
        assertThat(exp(checkIn("ap3-media@test.local", "{\"didWorkout\":true,\"mediaUrls\":[\"/uploads/attendance/a.jpg\"]}")))
                .isEqualTo(8);
    }

    @Test
    void 메모는_저장하지만_점수에_넣지_않고_없어진_강도는_무시한다() throws Exception {
        String body = checkIn("ap4-old@test.local",
                "{\"didWorkout\":true,\"workoutIntensity\":\"hard\",\"memo\":\"bench PR record squat\"}");
        assertThat(exp(body)).isEqualTo(7);
        // 캐시된 예전 화면은 강도 · 자랑 멘트를 아직 보낸다 — 오류 없이 무시하고 응답에도 싣지 않는다
        assertThat(body).doesNotContain("workoutIntensity");
        assertThat((String) JsonPath.read(body, "$.memo")).isEqualTo("bench PR record squat");
    }

    @Test
    void 쉬었다는_0점() throws Exception {
        assertThat(exp(checkIn("ap5-rest@test.local", "{\"didWorkout\":false}"))).isEqualTo(0);
    }
}
