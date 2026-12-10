package com.blog.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.auth.domain.RefreshToken;
import com.blog.auth.domain.RefreshTokenHash;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
class RefreshTokenRepositoryTest {

    private static final RefreshTokenHash HASH_ONE =
            new RefreshTokenHash(
                    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
    private static final RefreshTokenHash HASH_TWO =
            new RefreshTokenHash(
                    "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
    private static final RefreshTokenHash HASH_THREE =
            new RefreshTokenHash(
                    "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc");
    private static final Instant ISSUED_AT = Instant.parse("2026-12-10T00:00:00Z");
    private static final Instant EXPIRES_AT = ISSUED_AT.plusSeconds(1_209_600L);

    private final RefreshTokenRepository refreshTokenRepository;

    @Autowired
    RefreshTokenRepositoryTest(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Test
    void savesAndFindsRefreshTokenByHash() {
        RefreshToken saved =
                refreshTokenRepository.saveAndFlush(
                        RefreshToken.issue(1L, HASH_ONE, ISSUED_AT, EXPIRES_AT));

        assertThat(saved.getId()).isNotNull();
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(HASH_ONE);
        assertThat(found).isPresent();
        assertThat(found.get().getMemberId()).isEqualTo(1L);
        assertThat(found.get().getTokenFamily()).isEqualTo(saved.getTokenFamily());
        assertThat(found.get().isRevoked()).isFalse();
        assertThat(refreshTokenRepository.findByTokenHash(HASH_TWO)).isEmpty();
    }

    @Test
    void rejectsDuplicateTokenHashWithUniqueConstraintViolation() {
        refreshTokenRepository.saveAndFlush(
                RefreshToken.issue(1L, HASH_ONE, ISSUED_AT, EXPIRES_AT));

        RefreshToken duplicate = RefreshToken.issue(2L, HASH_ONE, ISSUED_AT, EXPIRES_AT);

        assertThatThrownBy(() -> refreshTokenRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void revokesOnlyTargetTokenFamilyAndLeavesOtherFamiliesActive() {
        RefreshToken familyOneFirst =
                refreshTokenRepository.saveAndFlush(
                        RefreshToken.issue(1L, HASH_ONE, ISSUED_AT, EXPIRES_AT));
        RefreshToken familyOneSecond =
                familyOneFirst.rotate(
                        HASH_TWO, ISSUED_AT.plusSeconds(10), EXPIRES_AT.plusSeconds(10));
        refreshTokenRepository.saveAndFlush(familyOneFirst);
        refreshTokenRepository.saveAndFlush(familyOneSecond);

        RefreshToken familyTwoToken =
                refreshTokenRepository.saveAndFlush(
                        RefreshToken.issue(1L, HASH_THREE, ISSUED_AT, EXPIRES_AT));

        int revokedCount =
                refreshTokenRepository.revokeAllByTokenFamily(familyOneFirst.getTokenFamily());

        assertThat(revokedCount).isEqualTo(1);
        List<RefreshToken> familyOneTokens =
                refreshTokenRepository.findAllByTokenFamily(familyOneFirst.getTokenFamily());
        assertThat(familyOneTokens).hasSize(2).allMatch(RefreshToken::isRevoked);

        RefreshToken untouchedFamilyTwo =
                refreshTokenRepository.findByTokenHash(HASH_THREE).orElseThrow();
        assertThat(untouchedFamilyTwo.getTokenFamily()).isEqualTo(familyTwoToken.getTokenFamily());
        assertThat(untouchedFamilyTwo.isRevoked()).isFalse();
    }

    @Test
    void revokesAllFamiliesForTargetMemberAndLeavesOtherMembersActive() {
        refreshTokenRepository.saveAndFlush(
                RefreshToken.issue(1L, HASH_ONE, ISSUED_AT, EXPIRES_AT));
        refreshTokenRepository.saveAndFlush(
                RefreshToken.issue(1L, HASH_TWO, ISSUED_AT, EXPIRES_AT));
        refreshTokenRepository.saveAndFlush(
                RefreshToken.issue(2L, HASH_THREE, ISSUED_AT, EXPIRES_AT));

        int revokedCount = refreshTokenRepository.revokeAllByMemberId(1L);

        assertThat(revokedCount).isEqualTo(2);
        assertThat(refreshTokenRepository.findByTokenHash(HASH_ONE).orElseThrow().isRevoked())
                .isTrue();
        assertThat(refreshTokenRepository.findByTokenHash(HASH_TWO).orElseThrow().isRevoked())
                .isTrue();
        assertThat(refreshTokenRepository.findByTokenHash(HASH_THREE).orElseThrow().isRevoked())
                .isFalse();
    }
}
