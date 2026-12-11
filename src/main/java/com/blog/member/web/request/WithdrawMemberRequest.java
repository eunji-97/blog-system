package com.blog.member.web.request;

import jakarta.validation.constraints.NotBlank;

public record WithdrawMemberRequest(
        @NotBlank(message = "현재 비밀번호는 비어 있을 수 없습니다.") String currentRawPassword) {

    @Override
    public String toString() {
        return "WithdrawMemberRequest[currentRawPassword=****]";
    }
}
