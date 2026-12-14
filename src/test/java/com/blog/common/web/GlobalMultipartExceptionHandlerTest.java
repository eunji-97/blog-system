package com.blog.common.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.blog.common.exception.BusinessException;
import com.blog.common.exception.CommonErrorCode;
import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

@WebMvcTest(controllers = GlobalMultipartExceptionHandlerTest.UploadTestController.class)
@Import({
    GlobalExceptionHandler.class,
    GlobalMultipartExceptionHandlerTest.UploadTestController.class
})
@AutoConfigureMockMvc(addFilters = false)
class GlobalMultipartExceptionHandlerTest {

    private final MockMvc mockMvc;

    @Autowired
    GlobalMultipartExceptionHandlerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void handlesPayloadTooLargeBusinessExceptionAs413() throws Exception {
        mockMvc.perform(get("/test-upload-errors/business-413"))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("PROFILE_IMAGE_TOO_LARGE"))
                .andExpect(jsonPath("$.message").value("프로필 이미지 크기는 5MB를 초과할 수 없습니다."))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesMaxUploadSizeExceededExceptionAs413() throws Exception {
        mockMvc.perform(get("/test-upload-errors/max-upload"))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.PAYLOAD_TOO_LARGE.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void handlesMissingServletRequestPartAs400() throws Exception {
        mockMvc.perform(multipart("/test-upload-errors/part"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.INVALID_INPUT.name()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Controller
    @ResponseBody
    static class UploadTestController {

        @GetMapping("/test-upload-errors/business-413")
        void throwBusiness413() {
            throw new BusinessException(
                    "PROFILE_IMAGE_TOO_LARGE",
                    ErrorCategory.PAYLOAD_TOO_LARGE,
                    "프로필 이미지 크기는 5MB를 초과할 수 없습니다.");
        }

        @GetMapping("/test-upload-errors/max-upload")
        void throwMaxUpload() {
            throw new MaxUploadSizeExceededException(5 * 1024 * 1024L);
        }

        @PostMapping("/test-upload-errors/part")
        String requireFilePart(@RequestPart("file") MultipartFile file) {
            return file.getName();
        }
    }
}
