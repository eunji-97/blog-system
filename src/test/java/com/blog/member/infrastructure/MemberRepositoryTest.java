package com.blog.member.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.domain.ProfileImageKey;
import com.blog.member.domain.ProfileImageType;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
class MemberRepositoryTest {

    private static final PasswordHash VALID_HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");
    private static final Instant WITHDRAWN_AT = Instant.parse("2026-12-11T01:00:00Z");

    private final MemberRepository memberRepository;
    private final EntityManager entityManager;

    @Autowired
    MemberRepositoryTest(MemberRepository memberRepository, EntityManager entityManager) {
        this.memberRepository = memberRepository;
        this.entityManager = entityManager;
    }

    @Test
    void savesAndFindsMemberByNormalizedEmailAndChecksExistence() {
        Member member =
                Member.register(new Email("  Member@Blog.COM  "), VALID_HASH, new Nickname("블로거1"));

        Member saved = memberRepository.saveAndFlush(member);

        assertThat(saved.getId()).isNotNull();
        Optional<Member> found = memberRepository.findByEmail(new Email("member@blog.com"));
        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
        assertThat(found.get().getEmail()).isEqualTo(new Email("member@blog.com"));
        assertThat(found.get().getPasswordHash()).isEqualTo(VALID_HASH);
        assertThat(found.get().getNickname()).isEqualTo(new Nickname("블로거1"));

        assertThat(memberRepository.existsByEmail(new Email("MEMBER@BLOG.COM"))).isTrue();
        assertThat(memberRepository.existsByEmail(new Email("other@blog.com"))).isFalse();
        assertThat(memberRepository.existsByNickname(new Nickname("블로거1"))).isTrue();
        assertThat(memberRepository.existsByNickname(new Nickname("블로거2"))).isFalse();
    }

    @Test
    void returnsEmptyWhenEmailDoesNotExist() {
        Optional<Member> found = memberRepository.findByEmail(new Email("missing@blog.com"));

        assertThat(found).isEmpty();
    }

    @Test
    void rejectsDuplicateEmailWithUniqueConstraintViolation() {
        memberRepository.saveAndFlush(
                Member.register(new Email("member@blog.com"), VALID_HASH, new Nickname("블로거1")));

        Member duplicateEmailMember =
                Member.register(new Email("  MEMBER@BLOG.COM  "), VALID_HASH, new Nickname("블로거2"));

        assertThatThrownBy(() -> memberRepository.saveAndFlush(duplicateEmailMember))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsDuplicateNicknameWithUniqueConstraintViolation() {
        memberRepository.saveAndFlush(
                Member.register(new Email("one@blog.com"), VALID_HASH, new Nickname("블로거1")));

        Member duplicateNicknameMember =
                Member.register(new Email("two@blog.com"), VALID_HASH, new Nickname("블로거1"));

        assertThatThrownBy(() -> memberRepository.saveAndFlush(duplicateNicknameMember))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void persistsWithdrawnMemberWithNullPersonalDataAndExcludesFromActiveQueries() {
        Email email = new Email("withdraw@blog.com");
        Nickname nickname = new Nickname("탈퇴예정1");
        ProfileImageKey imageKey = ProfileImageKey.generate(ProfileImageType.PNG);
        Member saved = memberRepository.saveAndFlush(Member.register(email, VALID_HASH, nickname));
        saved.changeProfileImage(imageKey);
        entityManager.flush();
        entityManager.clear();

        Long memberId = saved.getId();
        Member withImage = memberRepository.findById(memberId).orElseThrow();
        assertThat(withImage.getProfileImageKey()).isEqualTo(imageKey);
        assertThat(memberRepository.findByIdAndStatus(memberId, MemberStatus.ACTIVE)).isPresent();
        assertThat(memberRepository.findByEmailAndStatus(email, MemberStatus.ACTIVE)).isPresent();
        assertThat(memberRepository.existsByIdAndStatus(memberId, MemberStatus.ACTIVE)).isTrue();

        withImage.withdraw(WITHDRAWN_AT);
        entityManager.flush();
        entityManager.clear();

        Member reloaded = memberRepository.findById(memberId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(reloaded.isWithdrawn()).isTrue();
        assertThat(reloaded.getWithdrawnAt()).isEqualTo(WITHDRAWN_AT);
        assertThat(reloaded.getEmail()).isNull();
        assertThat(reloaded.getNickname()).isNull();
        assertThat(reloaded.getPasswordHash()).isNull();
        assertThat(reloaded.getProfileImageKey()).isNull();

        assertThat(memberRepository.findByIdAndStatus(memberId, MemberStatus.ACTIVE)).isEmpty();
        assertThat(memberRepository.findByEmailAndStatus(email, MemberStatus.ACTIVE)).isEmpty();
        assertThat(memberRepository.existsByIdAndStatus(memberId, MemberStatus.ACTIVE)).isFalse();
        assertThat(memberRepository.existsByEmail(email)).isFalse();
        assertThat(memberRepository.existsByNickname(nickname)).isFalse();
        assertThat(memberRepository.findReferencedProfileImageKeys(List.of(imageKey))).isEmpty();
    }

    @Test
    void findsOnlyReferencedProfileImageKeysFromCandidateBatch() {
        Member member =
                memberRepository.saveAndFlush(
                        Member.register(
                                new Email("img@blog.com"), VALID_HASH, new Nickname("이미저1")));
        ProfileImageKey referencedKey = ProfileImageKey.generate(ProfileImageType.PNG);
        ProfileImageKey orphanKey = ProfileImageKey.generate(ProfileImageType.JPEG);
        member.changeProfileImage(referencedKey);
        entityManager.flush();
        entityManager.clear();

        Set<ProfileImageKey> found =
                memberRepository.findReferencedProfileImageKeys(List.of(referencedKey, orphanKey));

        assertThat(found).containsExactly(referencedKey);
    }

    @Test
    void allowsMultipleWithdrawnMembersWithNullPersonalDataAndReRegistrationWithSameValues() {
        Email emailOne = new Email("first@blog.com");
        Nickname nicknameOne = new Nickname("첫번째회원1");
        Member first =
                memberRepository.saveAndFlush(Member.register(emailOne, VALID_HASH, nicknameOne));
        Member second =
                memberRepository.saveAndFlush(
                        Member.register(
                                new Email("second@blog.com"), VALID_HASH, new Nickname("두번째회원2")));

        first.withdraw(WITHDRAWN_AT);
        second.withdraw(WITHDRAWN_AT.plusSeconds(30));
        entityManager.flush();
        entityManager.clear();

        Member reRegistered =
                memberRepository.saveAndFlush(Member.register(emailOne, VALID_HASH, nicknameOne));

        assertThat(reRegistered.getId()).isNotNull().isNotEqualTo(first.getId());
        assertThat(reRegistered.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(reRegistered.getEmail()).isEqualTo(emailOne);
        assertThat(reRegistered.getNickname()).isEqualTo(nicknameOne);
        assertThat(memberRepository.count()).isEqualTo(3L);
    }
}
