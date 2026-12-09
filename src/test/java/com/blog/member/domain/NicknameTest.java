package com.blog.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NicknameTest {

    @ParameterizedTest
    @ValueSource(strings = {"가나", "12", "블로거123", "가나다라마바사아자차카타파하123456"})
    void createsNicknameWhenContainingOnlyKoreanAndDigitsWithinLengthRange(String validValue) {
        Nickname nickname = new Nickname(validValue);

        assertThat(nickname.value()).isEqualTo(validValue);
    }

    @Test
    void rejectsNullNickname() {
        assertThatThrownBy(() -> new Nickname(null))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_NICKNAME);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "가",
                "1",
                "가나다라마바사아자차카타파하1234567" // 21 characters
            })
    void rejectsNicknameOutsideLengthRange(String invalidValue) {
        assertThatThrownBy(() -> new Nickname(invalidValue))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_NICKNAME);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "한글a", // English letter
                "abc12", // English letters
                "한 글", // space inside
                " 한글", // leading space
                "한글 ", // trailing space
                "한글!", // special character
                "한글_1", // underscore
                "ㅋㅋ12", // standalone consonant jamo
                "ㅏㅏ12", // standalone vowel jamo
                "한글😀" // emoji
            })
    void rejectsNicknameWithDisallowedCharacters(String invalidValue) {
        assertThatThrownBy(() -> new Nickname(invalidValue))
                .isInstanceOf(MemberDomainException.class)
                .satisfies(exception -> {
                    MemberDomainException domainException = (MemberDomainException) exception;
                    assertThat(domainException.getErrorCode())
                            .isEqualTo(MemberErrorCode.INVALID_NICKNAME);
                    assertThat(domainException.getMessage()).isNotBlank();
                });
    }
}
