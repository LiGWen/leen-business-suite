package com.leen.suite.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;

/** 仅由 CI 的专用 Redis 服务启用。随机前缀，退出只删除本次会话，不清库。 */
@ActiveProfiles("redis")
@SpringBootTest(
    properties = {
        "spring.datasource.url=jdbc:h2:mem:redis_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=6379",
        "spring.ai.model.chat=none",
        "LEEN_DEMO_PASSWORD=isolated-test-only",
    }
)
@AutoConfigureMockMvc
class RedisSessionTest {

    private static final String PREFIX = "leen:test:" + UUID.randomUUID();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("spring.session.redis.namespace", () -> PREFIX);
    }

    @Test
    void redisKeepsCommonSettingsWithoutOpeningAConnection(
        @Autowired org.springframework.core.env.Environment environment,
        @Autowired org.springframework.session.SessionRepository<?> sessions
    ) {
        assertThat(environment.getProperty("spring.ai.model.audio.speech")).isEqualTo("none");
        assertThat(environment.getProperty("server.servlet.session.cookie.same-site")).isEqualTo("strict");
        assertThat(environment.getProperty("spring.data.redis.timeout")).isEqualTo("2s");
        assertThat(sessions).isInstanceOf(org.springframework.session.data.redis.RedisSessionRepository.class);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "TEST_REDIS", matches = "true")
    void loginPersistsAnExpiringSessionAndLogoutRevokesIt(
        @Autowired MockMvc mvc,
        @Autowired StringRedisTemplate redis,
        @Autowired ObjectMapper json
    ) throws Exception {
        var response = mvc
            .perform(
                post("/api/login")
                    .header("X-Leen", "1")
                    .contentType("application/json")
                    .content(json.writeValueAsBytes(Map.of("username", "admin", "password", "isolated-test-only")))
            )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
        String session = response
            .getHeaders("Set-Cookie")
            .stream()
            .filter(h -> h.startsWith("SESSION="))
            .findFirst()
            .orElseThrow()
            .split(";", 2)[0]
            .substring("SESSION=".length());
        var cookie = new jakarta.servlet.http.Cookie("SESSION", session);
        String id = new String(Base64.getDecoder().decode(session), java.nio.charset.StandardCharsets.UTF_8);
        String key = PREFIX + ":sessions:" + id;
        assertThat(redis.getExpire(key)).isPositive();
        mvc.perform(get("/api/me").cookie(cookie))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("admin"));
        mvc.perform(post("/api/logout").cookie(cookie).header("X-Leen", "1")).andExpect(status().isOk());
        assertThat(redis.hasKey(key)).isFalse();
        mvc.perform(get("/api/me").cookie(cookie)).andExpect(status().isUnauthorized());
    }
}
