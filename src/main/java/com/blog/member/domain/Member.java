package com.blog.member.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Entity
@Table(
        name = "members",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_members_email", columnNames = "email"),
            @UniqueConstraint(name = "uk_members_nickname", columnNames = "nickname")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@ToString(of = {"id", "email", "nickname", "profileImageKey", "status", "withdrawnAt"})
public class Member {

    private static final int PASSWORD_HASH_MAX_LENGTH = 255;
    private static final int STATUS_MAX_LENGTH = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    @AttributeOverride(
            name = "value",
            column = @Column(name = "email", nullable = true, length = Email.MAX_LENGTH))
    private Email email;

    @Embedded
    @AttributeOverride(
            name = "value",
            column =
                    @Column(
                            name = "password_hash",
                            nullable = true,
                            length = PASSWORD_HASH_MAX_LENGTH))
    private PasswordHash passwordHash;

    @Embedded
    @AttributeOverride(
            name = "value",
            column = @Column(name = "nickname", nullable = true, length = Nickname.MAX_LENGTH))
    private Nickname nickname;

    @Embedded
    @AttributeOverride(
            name = "value",
            column =
                    @Column(
                            name = "profile_image_key",
                            nullable = true,
                            length = ProfileImageKey.MAX_LENGTH))
    private ProfileImageKey profileImageKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = STATUS_MAX_LENGTH)
    private MemberStatus status;

    @Column(name = "withdrawn_at", nullable = true)
    private Instant withdrawnAt;

    private Member(Email email, PasswordHash passwordHash, Nickname nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.status = MemberStatus.ACTIVE;
    }

    public static Member register(Email email, PasswordHash passwordHash, Nickname nickname) {
        if (email == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_EMAIL, "이메일은 비어 있을 수 없습니다.");
        }
        if (passwordHash == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PASSWORD_HASH);
        }
        if (nickname == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_NICKNAME, "닉네임은 비어 있을 수 없습니다.");
        }
        return new Member(email, passwordHash, nickname);
    }

    public boolean isWithdrawn() {
        return this.status == MemberStatus.WITHDRAWN;
    }

    public void changeNickname(Nickname newNickname) {
        ensureActive();
        if (newNickname == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_NICKNAME, "닉네임은 비어 있을 수 없습니다.");
        }
        this.nickname = newNickname;
    }

    public void changePassword(PasswordHash newPasswordHash) {
        ensureActive();
        if (newPasswordHash == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PASSWORD_HASH);
        }
        this.passwordHash = newPasswordHash;
    }

    public void changeProfileImage(ProfileImageKey newProfileImageKey) {
        ensureActive();
        if (newProfileImageKey == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        this.profileImageKey = newProfileImageKey;
    }

    @SuppressWarnings("PMD.NullAssignment")
    public void removeProfileImage() {
        ensureActive();
        this.profileImageKey = null;
    }

    @SuppressWarnings("PMD.NullAssignment")
    public void withdraw(Instant withdrawnAt) {
        ensureActive();
        if (withdrawnAt == null) {
            throw new IllegalArgumentException("탈퇴 시각은 비어 있을 수 없습니다.");
        }
        this.status = MemberStatus.WITHDRAWN;
        this.withdrawnAt = withdrawnAt;
        this.email = null;
        this.nickname = null;
        this.passwordHash = null;
        this.profileImageKey = null;
    }

    private void ensureActive() {
        if (isWithdrawn()) {
            throw new MemberDomainException(MemberErrorCode.ALREADY_WITHDRAWN);
        }
    }
}
