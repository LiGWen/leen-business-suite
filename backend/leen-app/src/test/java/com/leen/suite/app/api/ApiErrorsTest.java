package com.leen.suite.app.api;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

class ApiErrorsTest {

    @RestController
    static class BrokenController {

        @GetMapping("/api/broken")
        Object broken() {
            throw new IllegalStateException("private-database-detail");
        }
    }

    @Test
    void internalErrorsNeverReturnTheExceptionOrItsMessage() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new BrokenController())
            .setControllerAdvice(new ApiErrors(), new ApiResponses())
            .build();
        try (var ignored = MDC.putCloseable("requestId", "test-id")) {
            mvc.perform(get("/api/broken").header("X-Leen-Api", "2"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.requestId").value("test-id"))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(content().string(not(containsString("private-database-detail"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
        }
    }
}
