package com.blog.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.common.exception.ErrorCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PostTitleTest {

    @Test
    void trimsAndAcceptsBoundaryLengths() {
        PostTitle minTitle = new PostTitle("  a  ");
        String hundredChars = "가".repeat(PostTitle.MAX_LENGTH);
        PostTitle maxTitle = new PostTitle(" " + hundredChars + " ");

        assertThat(minTitle.value()).isEqualTo("a");
        assertThat(maxTitle.value()).isEqualTo(hundredChars);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void rejectsNullEmptyAndBlankTitles(String rawTitle) {
        assertThatThrownBy(() -> new PostTitle(rawTitle))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.INVALID_POST_TITLE);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @Test
    void rejectsTitleExceeding100Characters() {
        String tooLong = "a".repeat(PostTitle.MAX_LENGTH + 1);

        assertThatThrownBy(() -> new PostTitle(tooLong))
                .isInstanceOf(PostDomainException.class)
                .satisfies(exception -> {
                    PostDomainException domainException = (PostDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(PostErrorCode.INVALID_POST_TITLE);
                    assertThat(domainException.getCategory())
                            .isEqualTo(ErrorCategory.INVALID_INPUT);
                });
    }
}
