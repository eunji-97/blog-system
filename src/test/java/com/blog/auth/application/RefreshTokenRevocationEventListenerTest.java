package com.blog.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.blog.auth.infrastructure.RefreshTokenRepository;
import com.blog.member.application.MemberPasswordChangedEvent;
import com.blog.member.application.MemberWithdrawnEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenRevocationEventListenerTest {

    @Mock private RefreshTokenRepository refreshTokenRepository;

    @Test
    void revokesAllRefreshTokensForMemberOnPasswordChangedEvent() {
        RefreshTokenRevocationEventListener listener =
                new RefreshTokenRevocationEventListener(refreshTokenRepository);
        MemberPasswordChangedEvent event = new MemberPasswordChangedEvent(42L);

        listener.onPasswordChanged(event);

        assertThat(event.memberId()).isEqualTo(42L);
        verify(refreshTokenRepository).revokeAllByMemberId(42L);
    }

    @Test
    void rejectsNullMemberIdInPasswordChangedEvent() {
        assertThatThrownBy(() -> new MemberPasswordChangedEvent(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void revokesAllRefreshTokensForMemberOnMemberWithdrawnEvent() {
        RefreshTokenRevocationEventListener listener =
                new RefreshTokenRevocationEventListener(refreshTokenRepository);
        MemberWithdrawnEvent event = new MemberWithdrawnEvent(77L);

        listener.onMemberWithdrawn(event);

        assertThat(event.memberId()).isEqualTo(77L);
        verify(refreshTokenRepository).revokeAllByMemberId(77L);
    }

    @Test
    void rejectsNullMemberIdInMemberWithdrawnEvent() {
        assertThatThrownBy(() -> new MemberWithdrawnEvent(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
