package com.blog.member.application;

import com.blog.member.domain.Member;

public record MemberResult(Long id, String email, String nickname, String profileImageUrl) {

    public static MemberResult from(Member member) {
        return new MemberResult(
                member.getId(),
                member.getEmail().value(),
                member.getNickname().value(),
                ProfileImageUrlResolver.toUrl(member.getProfileImageKey()));
    }
}
