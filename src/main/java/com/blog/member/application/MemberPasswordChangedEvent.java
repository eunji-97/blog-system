package com.blog.member.application;

public record MemberPasswordChangedEvent(Long memberId) {

    public MemberPasswordChangedEvent {
        if (memberId == null) {
            throw new IllegalArgumentException("회원 식별자는 비어 있을 수 없습니다.");
        }
    }
}
