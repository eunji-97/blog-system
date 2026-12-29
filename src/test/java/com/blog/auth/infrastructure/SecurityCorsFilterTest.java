package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

@WebMvcTest(controllers = SecurityCorsFilterTest.CorsTestController.class)
@Import({
    SecurityConfig.class,
    JwtTokenProvider.class,
    SecurityCorsFilterTest.CorsTestController.class
})
@EnableConfigurationProperties({JwtProperties.class, CorsProperties.class})
class SecurityCorsFilterTest {

    private static final String ALLOWED_LOCALHOST_ORIGIN = "http://localhost:8081";
    private static final String DISALLOWED_ORIGIN = "http://evil.example.com";

    private final MockMvc mockMvc;

    @Autowired
    SecurityCorsFilterTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8081", "http://127.0.0.1:8081"})
    void permitsCorsPreflightFromAllowedOriginsWithoutAuthentication(String origin)
            throws Exception {
        mockMvc.perform(
                        options("/api/v1/members/me")
                                .header(HttpHeaders.ORIGIN, origin)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PATCH")
                                .header(
                                        HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                                        "Authorization, Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andExpect(
                        header().string(
                                        HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS,
                                        "GET,POST,PUT,PATCH,DELETE,OPTIONS"))
                .andExpect(
                        header().string(
                                        HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                                        "Authorization, Content-Type"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_MAX_AGE, "3600"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void attachesCorsHeadersToAllowedOriginResponsesIncludingUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/posts").header(HttpHeaders.ORIGIN, ALLOWED_LOCALHOST_ORIGIN))
                .andExpect(status().isOk())
                .andExpect(
                        header().string(
                                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                                        ALLOWED_LOCALHOST_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Location"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.ORIGIN, ALLOWED_LOCALHOST_ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(
                        header().string(
                                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                                        ALLOWED_LOCALHOST_ORIGIN))
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()));
    }

    @Test
    void rejectsCorsPreflightAndActualRequestFromDisallowedOrigin() throws Exception {
        mockMvc.perform(
                        options("/api/v1/members/me")
                                .header(HttpHeaders.ORIGIN, DISALLOWED_ORIGIN)
                                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        mockMvc.perform(get("/api/v1/posts").header(HttpHeaders.ORIGIN, DISALLOWED_ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void buildsCorsConfigurationSourceFromProperties() {
        SecurityConfig securityConfig = new SecurityConfig();
        CorsProperties properties =
                new CorsProperties(List.of(ALLOWED_LOCALHOST_ORIGIN), true, 1800L);

        CorsConfigurationSource source = securityConfig.corsConfigurationSource(properties);
        MockHttpServletRequest apiRequest = new MockHttpServletRequest("GET", "/api/v1/posts");
        CorsConfiguration apiConfig = source.getCorsConfiguration(apiRequest);

        assertThat(apiConfig).isNotNull();
        assertThat(apiConfig.getAllowedOrigins()).containsExactly(ALLOWED_LOCALHOST_ORIGIN);
        assertThat(apiConfig.getAllowedMethods())
                .containsExactly("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
        assertThat(apiConfig.getAllowedHeaders()).containsExactly("*");
        assertThat(apiConfig.getExposedHeaders()).containsExactly("Location");
        assertThat(apiConfig.getAllowCredentials()).isTrue();
        assertThat(apiConfig.getMaxAge()).isEqualTo(1800L);

        MockHttpServletRequest nonApiRequest = new MockHttpServletRequest("GET", "/health");
        assertThat(source.getCorsConfiguration(nonApiRequest)).isNull();
    }

    @RestController
    static class CorsTestController {

        @GetMapping("/posts")
        String posts() {
            return "posts";
        }

        @GetMapping("/members/me")
        String me() {
            return "me";
        }
    }
}
