package com.blog.member.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
class MemberRepositoryTest {

    private static final PasswordHash VALID_HASH =
            new PasswordHash("$2a$10$exampleBcryptHashStringValue1234567890123456789012");

    private final MemberRepository memberRepository;

    @Autowired
    MemberRepositoryTest(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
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
}
