package com.blog.common.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.common.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
        controllers = {
            WebMvcConfigTest.SampleRestController.class,
            WebMvcConfigTest.SampleMvcController.class
        },
        excludeFilters =
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = GlobalExceptionHandler.class))
@Import({
    WebMvcConfig.class,
    WebMvcConfigTest.SampleRestController.class,
    WebMvcConfigTest.SampleMvcController.class
})
@AutoConfigureMockMvc(addFilters = false)
class WebMvcConfigTest {

    private final MockMvc mockMvc;

    @Autowired
    WebMvcConfigTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void prefixesApiV1OnlyForRestControllersInBasePackage() throws Exception {
        mockMvc.perform(get("/api/v1/ping"))
                .andExpect(status().isOk())
                .andExpect(content().string("pong"));

        mockMvc.perform(get("/ping")).andExpect(status().isNotFound());

        mockMvc.perform(get("/mvc-only"))
                .andExpect(status().isOk())
                .andExpect(content().string("mvc"));

        mockMvc.perform(get("/api/v1/mvc-only")).andExpect(status().isNotFound());
    }

    @RestController
    static class SampleRestController {

        @GetMapping("/ping")
        String ping() {
            return "pong";
        }
    }

    @Controller
    static class SampleMvcController {

        @GetMapping("/mvc-only")
        @ResponseBody
        String mvcOnly() {
            return "mvc";
        }
    }
}
