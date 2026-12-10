package com.blog.auth.application;

import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.member.application.MemberPasswordChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefreshTokenRevocationEventListener {

    private final RefreshTokenRepository refreshTokenRepository;

    @EventListener
    public void onPasswordChanged(MemberPasswordChangedEvent event) {
        refreshTokenRepository.revokeAllByMemberId(event.memberId());
    }
}
