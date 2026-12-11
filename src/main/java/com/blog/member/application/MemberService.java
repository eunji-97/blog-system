package com.blog.member.application;

import com.blog.member.domain.Email;
import com.blog.member.domain.Member;
import com.blog.member.domain.MemberDomainException;
import com.blog.member.domain.MemberErrorCode;
import com.blog.member.domain.MemberStatus;
import com.blog.member.domain.Nickname;
import com.blog.member.domain.PasswordHash;
import com.blog.member.domain.RawPassword;
import com.blog.member.infrastructure.MemberRepository;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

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
        return MemberResult.from(findActiveMemberOrThrow(memberId));
    }

    @Transactional
    public MemberResult changeNickname(Long memberId, String rawNickname) {
        Nickname newNickname = new Nickname(rawNickname);
        Member member = findActiveMemberOrThrow(memberId);
        if (member.getNickname().equals(newNickname)) {
            return MemberResult.from(member);
        }
        if (memberRepository.existsByNickname(newNickname)) {
            throw new MemberDomainException(MemberErrorCode.DUPLICATE_NICKNAME);
        }
        member.changeNickname(newNickname);
        return MemberResult.from(member);
    }

    @Transactional
    public void changePassword(
            Long memberId, String currentRawPassword, String newRawPasswordValue) {
        if (currentRawPassword == null || currentRawPassword.isBlank()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_CURRENT_PASSWORD);
        }
        RawPassword newRawPassword = new RawPassword(newRawPasswordValue);
        Member member = findActiveMemberOrThrow(memberId);
        String storedHash = member.getPasswordHash().value();
        if (!passwordEncoder.matches(currentRawPassword, storedHash)) {
            throw new MemberDomainException(MemberErrorCode.INVALID_CURRENT_PASSWORD);
        }
        if (passwordEncoder.matches(newRawPassword.value(), storedHash)) {
            throw new MemberDomainException(MemberErrorCode.SAME_AS_CURRENT_PASSWORD);
        }
        PasswordHash newPasswordHash =
                new PasswordHash(passwordEncoder.encode(newRawPassword.value()));
        member.changePassword(newPasswordHash);
        eventPublisher.publishEvent(new MemberPasswordChangedEvent(member.getId()));
    }

    @Transactional
    public void withdraw(Long memberId, String currentRawPassword) {
        if (currentRawPassword == null || currentRawPassword.isBlank()) {
            throw new MemberDomainException(MemberErrorCode.INVALID_CURRENT_PASSWORD);
        }
        Member member = findActiveMemberOrThrow(memberId);
        if (!passwordEncoder.matches(currentRawPassword, member.getPasswordHash().value())) {
            throw new MemberDomainException(MemberErrorCode.INVALID_CURRENT_PASSWORD);
        }
        member.withdraw(clock.instant());
        eventPublisher.publishEvent(new MemberWithdrawnEvent(member.getId()));
    }

    private Member findActiveMemberOrThrow(Long memberId) {
        if (memberId == null) {
            throw new MemberDomainException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
        return memberRepository
                .findByIdAndStatus(memberId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new MemberDomainException(MemberErrorCode.MEMBER_NOT_FOUND));
    }
}
