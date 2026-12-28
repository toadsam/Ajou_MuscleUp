package com.ajou.muscleup.config;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API 문서(springdoc)가 기본으로 꺼져 있고, 켰을 때만 나오는지 본다.
 *
 * 문서는 API 목록 전체를 보여 주므로 운영에서 열리면 안 된다. 기본값이 "꺼짐"이고 local 프로필에서만 켠다
 * (application.properties). 테스트는 test 프로필이라 운영과 같은 기본값을 본다.
 * 첫 테스트가 깨지면 기본값이 "켜짐"으로 바뀐 것이다. 테스트를 고치지 말고 설정을 되돌린다.
 */
class ApiDocsToggleTest {

    /**
     * 운영이 읽는 설정 파일(src/main/resources)을 그대로 읽힌다.
     * 테스트에는 같은 이름의 src/test/resources/application.properties 가 있어서, 그냥 띄우면 운영용 파일을 읽지 않는다
     * (그래서 처음엔 이 테스트가 200 으로 실패했다). 테스트용 파일에 있던 두 값은 여기서 직접 준다.
     */
    @Nested
    @SpringBootTest(properties = {
            "spring.config.location=file:src/main/resources/",
            "spring.profiles.active=test",
            "food.catalog.load-on-startup=false"
    })
    @AutoConfigureMockMvc
    class 기본값 {

        @Autowired MockMvc mvc;

        @Test
        void 문서_주소가_없다() throws Exception {
            mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
            mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
        }
    }

    @Nested
    @SpringBootTest(properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
    @AutoConfigureMockMvc
    class 켰을_때 {

        @Autowired MockMvc mvc;

        @Test
        void 로그인_없이_문서가_나오고_컨트롤러의_API_가_들어_있다() throws Exception {
            mvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.info.title").value("득근득근 API"))
                    .andExpect(jsonPath("$.paths['/api/character/me'].get.summary").value("내 캐릭터 조회"))
                    .andExpect(jsonPath("$.components.securitySchemes.cookieAuth.in").value("cookie"));
        }
    }
}
