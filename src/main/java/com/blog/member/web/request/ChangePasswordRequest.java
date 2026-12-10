package com.blog.member.web.request;

import com.blog.member.domain.RawPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank(message = "현재 비밀번호는 비어 있을 수 없습니다.") String currentRawPassword,
        @NotBlank(message = "신규 비밀번호는 비어 있을 수 없습니다.")
                @Size(
                        min = RawPassword.MIN_LENGTH,
                        max = RawPassword.MAX_LENGTH,
                        message = "비밀번호 길이는 8자 이상 72자 이하이어야 합니다.")
                String newRawPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentRawPassword=****, newRawPassword=****]";
    }
}
