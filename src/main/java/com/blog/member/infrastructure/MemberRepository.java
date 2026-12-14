package com.blog.member.infrastructure;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.ProfileImageKey;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmail(Email email);

    boolean existsByNickname(Nickname nickname);

    Optional<Member> findByEmail(Email email);

    Optional<Member> findByIdAndStatus(Long id, MemberStatus status);

    Optional<Member> findByEmailAndStatus(Email email, MemberStatus status);

    boolean existsByIdAndStatus(Long id, MemberStatus status);

    @Query("select m.profileImageKey from Member m where m.profileImageKey in :keys")
    Set<ProfileImageKey> findReferencedProfileImageKeys(
            @Param("keys") Collection<ProfileImageKey> keys);
}
