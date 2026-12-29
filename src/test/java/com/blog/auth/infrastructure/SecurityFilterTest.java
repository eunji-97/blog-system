package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.auth.domain.AuthErrorCode;
import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
        controllers = {
            SecurityFilterTest.SecurityTestController.class,
            SecurityFilterTest.ContentSecurityTestController.class
        })
@Import({
    SecurityConfig.class,
    JwtTokenProvider.class,
    SecurityFilterTest.SecurityTestController.class,
    SecurityFilterTest.ContentSecurityTestController.class
})
@EnableConfigurationProperties({JwtProperties.class, CorsProperties.class})
class SecurityFilterTest {

    private final MockMvc mockMvc;
    private final JwtProperties jwtProperties;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;

    @Autowired
    SecurityFilterTest(
            MockMvc mockMvc,
            JwtProperties jwtProperties,
            JwtTokenProvider jwtTokenProvider,
            PasswordEncoder passwordEncoder) {
        this.mockMvc = mockMvc;
        this.jwtProperties = jwtProperties;
        this.jwtTokenProvider = jwtTokenProvider;
        this.passwordEncoder = passwordEncoder;
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void encodesAndMatchesPasswordWithBcrypt() {
        String encoded = passwordEncoder.encode("Secret123!");

        assertThat(encoded).isNotEqualTo("Secret123!").startsWith("$2a$");
        assertThat(passwordEncoder.matches("Secret123!", encoded)).isTrue();
        assertThat(passwordEncoder.matches("Wrong123!", encoded)).isFalse();
    }

    @Test
    void permitsPublicRegistrationAndLoginWithoutSession() throws Exception {
        mockMvc.perform(post("/api/v1/members"))
                .andExpect(status().isOk())
                .andExpect(content().string("registered"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(post("/api/v1/auth/login"))
                .andExpect(status().isOk())
                .andExpect(content().string("logged-in"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isOk())
                .andExpect(content().string("refreshed"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts"))
                .andExpect(status().isOk())
                .andExpect(content().string("posts"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts/1"))
                .andExpect(status().isOk())
                .andExpect(content().string("post:1"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts/1/comments"))
                .andExpect(status().isOk())
                .andExpect(content().string("comments:1"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/profile-images/sample.png"))
                .andExpect(status().isOk())
                .andExpect(content().string("image:sample.png"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void authenticatesProtectedEndpointWithValidBearerTokenAndCreatesNoSession() throws Exception {
        String token = jwtTokenProvider.createAccessToken(99L);

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string("member:99"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsProtectedEndpointWhenAuthorizationHeaderIsMissing() throws Exception {
        mockMvc.perform(get("/api/v1/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(get("/api/v1/posts/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        mockMvc.perform(post("/api/v1/posts/1/comments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.AUTHENTICATION_REQUIRED.name()))
                .andExpect(cookie().doesNotExist("JSESSIONID"));
    }

    @Test
    void rejectsProtectedEndpointWhenAuthorizationHeaderIsNotBearer() throws Exception {
        mockMvc.perform(get("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Basic abc123"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_TOKEN.name()))
                .andExpect(jsonPath("$.message").value("유효하지 않은 액세스 토큰입니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void rejectsProtectedEndpointWhenTokenIsTampered() throws Exception {
        String token = jwtTokenProvider.createAccessToken(99L);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.INVALID_TOKEN.name()))
                .andExpect(jsonPath("$.message").value("유효하지 않은 액세스 토큰입니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void rejectsProtectedEndpointWhenTokenIsExpired() throws Exception {
        Instant past =
                Instant.now().minusSeconds(jwtProperties.accessTokenExpirationSeconds() + 60);
        JwtTokenProvider pastIssuer =
                JwtTokenProvider.withClock(jwtProperties, Clock.fixed(past, ZoneOffset.UTC));
        String expiredToken = pastIssuer.createAccessToken(99L);

        mockMvc.perform(
                        get("/api/v1/members/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(AuthErrorCode.EXPIRED_TOKEN.name()))
                .andExpect(jsonPath("$.message").value("만료된 액세스 토큰입니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void clearsExistingSecurityContextWhenInvalidTokenIsProvided() throws Exception {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                1L, null, Collections.emptyList()));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtTokenProvider);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer invalid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain =
                (req, res) -> {
                    // no-op chain for unit test
                };

        filter.doFilter(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_CODE_ATTRIBUTE))
                .isEqualTo(AuthErrorCode.INVALID_TOKEN);
    }

    @RestController
    static class SecurityTestController {

        @PostMapping("/members")
        String register() {
            return "registered";
        }

        @PostMapping("/auth/login")
        String login() {
            return "logged-in";
        }

        @PostMapping("/auth/refresh")
        String refresh() {
            return "refreshed";
        }

        @PostMapping("/auth/logout")
        ResponseEntity<Void> logout() {
            return ResponseEntity.noContent().build();
        }

        @GetMapping("/members/me")
        String me(@AuthenticationPrincipal Long memberId) {
            return "member:" + memberId;
        }
    }

    @RestController
    static class ContentSecurityTestController {

        @GetMapping("/posts")
        String posts() {
            return "posts";
        }

        @GetMapping("/posts/me")
        String myPosts(@AuthenticationPrincipal Long memberId) {
            return "my-posts:" + memberId;
        }

        @GetMapping("/posts/{postId}")
        String post(@PathVariable Long postId) {
            return "post:" + postId;
        }

        @GetMapping("/posts/{postId}/comments")
        String comments(@PathVariable Long postId) {
            return "comments:" + postId;
        }

        @PostMapping("/posts/{postId}/comments")
        String createComment(@PathVariable Long postId) {
            return "created-comment:" + postId;
        }

        @GetMapping("/profile-images/{fileName}")
        String profileImage(@PathVariable String fileName) {
            return "image:" + fileName;
        }
    }
}
