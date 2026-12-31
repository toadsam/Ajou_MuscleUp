package com.ajou.muscleup.controller;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리자 목록(출석 기록 · 문의)은 검색어가 없어도 열려야 한다(#120).
 * 검색어가 null 인 채로 쿼리에 들어가면 PostgreSQL 이 타입을 몰라 lower(bytea) 오류로 500 이 났다.
 * 화면을 처음 열 때가 바로 검색어 없는 경우다.
 *
 * 검색어 없는 호출을 먼저 돌린다: 같은 쿼리를 검색어를 넣어 한 번 부르고 나면 null 도 통과해서,
 * 순서가 바뀌면 이 버그를 못 잡는다(고치기 전에 출석 쪽이 그렇게 통과했다).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AdminSearchTest {

    @Autowired
    MockMvc mvc;

    @Test
    @Order(1)
    void attendanceLogsOpenWithoutQuery() throws Exception {
        mvc.perform(get("/api/admin/attendance/logs").with(user("admin@test.local").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @Order(3)
    void attendanceLogsTreatBlankQueryAsNoQuery() throws Exception {
        mvc.perform(get("/api/admin/attendance/logs").param("query", "   ").with(user("admin@test.local").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @Order(4)
    void attendanceLogsSearchByQuery() throws Exception {
        mvc.perform(get("/api/admin/attendance/logs").param("query", "no-such-user").with(user("admin@test.local").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    @Order(2)
    void inquiriesOpenWithoutQuery() throws Exception {
        mvc.perform(get("/api/admin/support/inquiries").with(user("admin@test.local").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @Order(5)
    void inquiriesSearchByQuery() throws Exception {
        mvc.perform(get("/api/admin/support/inquiries").param("query", "no-such-inquiry").with(user("admin@test.local").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }
}
