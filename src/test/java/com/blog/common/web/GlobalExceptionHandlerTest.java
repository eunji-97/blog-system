package com.blog.common.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.common.exception.BusinessException;
import com.blog.common.exception.CommonErrorCode;
import com.blog.common.exception.ErrorCategory;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestController.class)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.TestController.class})
@AutoConfigureMockMvc(addFilters = false)
class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc;

    @Autowired
    GlobalExceptionHandlerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void handlesMemberDomainExceptionAsBadRequest() throws Exception {
        mockMvc.perform(get("/test-errors/domain"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EMAIL"))
                .andExpect(jsonPath("$.message").value("이메일 형식이 올바르지 않습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesConflictBusinessException() throws Exception {
        mockMvc.perform(get("/test-errors/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"))
                .andExpect(jsonPath("$.message").value("이미 등록된 이메일입니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesUnauthorizedBusinessException() throws Exception {
        mockMvc.perform(get("/test-errors/unauthorized"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"))
                .andExpect(jsonPath("$.message").value("이메일 또는 원문 비밀번호가 올바르지 않습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesNotFoundBusinessException() throws Exception {
        mockMvc.perform(get("/test-errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("회원을 찾을 수 없습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesForbiddenBusinessException() throws Exception {
        mockMvc.perform(get("/test-errors/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("POST_ACCESS_DENIED"))
                .andExpect(jsonPath("$.message").value("게시물에 대한 권한이 없습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesValidationExceptionWithoutExposingRejectedValue() throws Exception {
        String sensitiveInput = "Secret1!";
        mockMvc.perform(
                        post("/test-errors/validation")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"secret\":\"" + sensitiveInput + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.INVALID_INPUT.name()))
                .andExpect(jsonPath("$.message").value("길이는 10자 이상이어야 합니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(sensitiveInput))));
    }

    @Test
    void handlesMalformedJsonWithoutExposingPayload() throws Exception {
        String rawSecret = "MyRawPassword1!";
        mockMvc.perform(
                        post("/test-errors/validation")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"secret\": \"" + rawSecret))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.INVALID_REQUEST_BODY.name()))
                .andExpect(jsonPath("$.message").value("요청 본문을 읽을 수 없습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString(rawSecret))));
    }

    @Test
    void handlesDataIntegrityViolationWithoutExposingDatabaseDetails() throws Exception {
        mockMvc.perform(get("/test-errors/data-conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.DATA_CONFLICT.name()))
                .andExpect(jsonPath("$.message").value("이미 등록된 정보와 중복됩니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString("uk_members_email"))));
    }

    @Test
    void handlesUnexpectedExceptionWithoutExposingInternalDetails() throws Exception {
        mockMvc.perform(get("/test-errors/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.INTERNAL_SERVER_ERROR.name()))
                .andExpect(jsonPath("$.message").value("서버 내부 오류가 발생했습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(content().string(not(containsString("internal-db-secret"))));
    }

    @Test
    void handlesTypeMismatchAsBadRequest() throws Exception {
        mockMvc.perform(get("/test-errors/type/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.INVALID_INPUT.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Controller
    @ResponseBody
    static class TestController {

        @GetMapping("/test-errors/domain")
        void throwDomainException() {
            throw new MemberDomainException(MemberErrorCode.INVALID_EMAIL);
        }

        @GetMapping("/test-errors/conflict")
        void throwConflict() {
            throw new BusinessException(
                    "DUPLICATE_EMAIL", ErrorCategory.CONFLICT, "이미 등록된 이메일입니다.");
        }

        @GetMapping("/test-errors/unauthorized")
        void throwUnauthorized() {
            throw new BusinessException(
                    "AUTHENTICATION_FAILED",
                    ErrorCategory.UNAUTHORIZED,
                    "이메일 또는 원문 비밀번호가 올바르지 않습니다.");
        }

        @GetMapping("/test-errors/not-found")
        void throwNotFound() {
            throw new BusinessException(
                    "MEMBER_NOT_FOUND", ErrorCategory.NOT_FOUND, "회원을 찾을 수 없습니다.");
        }

        @GetMapping("/test-errors/forbidden")
        void throwForbidden() {
            throw new BusinessException(
                    "POST_ACCESS_DENIED", ErrorCategory.FORBIDDEN, "게시물에 대한 권한이 없습니다.");
        }

        @PostMapping("/test-errors/validation")
        void validate(@Valid @RequestBody ValidationRequest request) {
            // Validation endpoint for testing MethodArgumentNotValidException
        }

        @GetMapping("/test-errors/data-conflict")
        void throwDataConflict() {
            throw new DataIntegrityViolationException("Unique index violation: uk_members_email");
        }

        @GetMapping("/test-errors/unexpected")
        void throwUnexpected() {
            throw new IllegalStateException("internal-db-secret failure");
        }

        @GetMapping("/test-errors/type/{id}")
        String typeChecked(@PathVariable Long id) {
            return String.valueOf(id);
        }
    }

    record ValidationRequest(@Size(min = 10, message = "길이는 10자 이상이어야 합니다.") String secret) {}
}
