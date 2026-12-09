package com.blog.member.web.request;

import com.blog.member.domain.Nickname;
import com.blog.member.domain.RawPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterMemberRequest(
        @NotBlank(message = "이메일은 비어 있을 수 없습니다.") String email,
        @NotBlank(message = "원문 비밀번호는 비어 있을 수 없습니다.")
                @Size(
                        min = RawPassword.MIN_LENGTH,
                        max = RawPassword.MAX_LENGTH,
                        message = "원문 비밀번호 길이는 8자 이상 72자 이하이어야 합니다.")
                String rawPassword,
        @NotBlank(message = "닉네임은 비어 있을 수 없습니다.")
                @Size(
                        min = Nickname.MIN_LENGTH,
                        max = Nickname.MAX_LENGTH,
                        message = "닉네임 길이는 2자 이상 20자 이하이어야 합니다.")
                @Pattern(regexp = "^[가-힣0-9]+$", message = "닉네임은 완성형 한글과 숫자만 포함해야 합니다.")
                String nickname) {

    @Override
    public String toString() {
        return "RegisterMemberRequest[email="
                + email
                + ", rawPassword=****, nickname="
                + nickname
                + "]";
    }
}
