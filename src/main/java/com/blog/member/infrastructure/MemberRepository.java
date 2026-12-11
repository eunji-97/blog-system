package com.blog.member.infrastructure;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmail(Email email);

    boolean existsByNickname(Nickname nickname);

    Optional<Member> findByEmail(Email email);

    Optional<Member> findByIdAndStatus(Long id, MemberStatus status);

    Optional<Member> findByEmailAndStatus(Email email, MemberStatus status);

    boolean existsByIdAndStatus(Long id, MemberStatus status);
}
