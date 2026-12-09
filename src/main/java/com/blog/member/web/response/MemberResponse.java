package com.blog.member.web.response;

import com.blog.member.application.MemberResult;

public record MemberResponse(Long id, String email, String nickname) {

    public static MemberResponse from(MemberResult result) {
        return new MemberResponse(result.id(), result.email(), result.nickname());
    }
}
