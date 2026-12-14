package com.blog.comment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;

class CommentContentTest {

    @Test
    void acceptsTrimmedContentBetweenOneAndThousandCharacters() {
        assertThat(new CommentContent("  a  ").value()).isEqualTo("a");

        String maxContent = "가".repeat(CommentContent.MAX_LENGTH);
        assertThat(new CommentContent("  " + maxContent + "  ").value()).isEqualTo(maxContent);
    }

    @Test
    void rejectsNullBlankOrTooLongContent() {
        assertInvalidContent(null);
        assertInvalidContent("");
        assertInvalidContent("   \t\n  ");
        assertInvalidContent("가".repeat(CommentContent.MAX_LENGTH + 1));
    }

    private static void assertInvalidContent(String raw) {
        assertThatThrownBy(() -> new CommentContent(raw))
                .isInstanceOf(CommentDomainException.class)
                .satisfies(exception -> {
                    CommentDomainException domainException = (CommentDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(CommentErrorCode.INVALID_COMMENT_CONTENT);
                    assertThat(domainException.getCode()).isEqualTo("INVALID_COMMENT_CONTENT");
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });
    }
}
