package com.blog.member.application;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.domain.RawPassword;
import com.blog.member.infrastructure.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public MemberResult register(String rawEmail, String rawPasswordValue, String rawNickname) {
        Email email = new Email(rawEmail);
        RawPassword rawPassword = new RawPassword(rawPasswordValue);
        Nickname nickname = new Nickname(rawNickname);

        if (memberRepository.existsByEmail(email)) {
            throw new MemberDomainException(MemberErrorCode.DUPLICATE_EMAIL);
        }
        if (memberRepository.existsByNickname(nickname)) {
            throw new MemberDomainException(MemberErrorCode.DUPLICATE_NICKNAME);
        }

        PasswordHash passwordHash = new PasswordHash(passwordEncoder.encode(rawPassword.value()));
        Member saved = memberRepository.save(Member.register(email, passwordHash, nickname));
        return MemberResult.from(saved);
    }

    @Transactional(readOnly = true)
    public MemberResult findById(Long memberId) {
        if (memberId == null) {
            throw new MemberDomainException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        Member member =
                memberRepository
                        .findById(memberId)
                        .orElseThrow(
                                () -> new MemberDomainException(MemberErrorCode.MEMBER_NOT_FOUND));
        return MemberResult.from(member);
    }
}
