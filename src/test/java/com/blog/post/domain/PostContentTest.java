package com.blog.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PostContentTest {

    @Test
    void acceptsBoundaryLengthsAndPreservesLeadingAndTrailingWhitespace() {
        PostContent minContent = new PostContent("x");
        String formatted = "  첫 줄 들여쓰기\n두 번째 줄  \n";
        PostContent preserved = new PostContent(formatted);
        String tenThousandChars = "본".repeat(PostContent.MAX_LENGTH);
        PostContent maxContent = new PostContent(tenThousandChars);

        assertThat(minContent.value()).isEqualTo("x");
        assertThat(preserved.value()).isEqualTo(formatted);
        assertThat(maxContent.value()).isEqualTo(tenThousandChars);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n  "})
    void rejectsNullEmptyAndBlankContents(String rawContent) {
        assertThatThrownBy(() -> new PostContent(rawContent))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.INVALID_POST_CONTENT);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsContentExceeding10000Characters() {
        String tooLong = "본".repeat(PostContent.MAX_LENGTH + 1);

        assertThatThrownBy(() -> new PostContent(tooLong))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.INVALID_POST_CONTENT);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });
    }
}
