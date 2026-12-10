package com.blog.member.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
@ToString(of = {"id", "email", "nickname"})
public class Member {

    private static final int PASSWORD_HASH_MAX_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    @AttributeOverride(
            name = "value",
            column = @Column(name = "email", nullable = false, length = Email.MAX_LENGTH))
    private Email email;

    @Embedded
    @AttributeOverride(
            name = "value",
            column =
                    @Column(
                            name = "password_hash",
                            nullable = false,
                            length = PASSWORD_HASH_MAX_LENGTH))
    private PasswordHash passwordHash;

    @Embedded
    @AttributeOverride(
            name = "value",
            column = @Column(name = "nickname", nullable = false, length = Nickname.MAX_LENGTH))
    private Nickname nickname;

    private Member(Email email, PasswordHash passwordHash, Nickname nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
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

    public void changeNickname(Nickname newNickname) {
        if (newNickname == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_NICKNAME, "닉네임은 비어 있을 수 없습니다.");
        }
        this.nickname = newNickname;
    }

    public void changePassword(PasswordHash newPasswordHash) {
        if (newPasswordHash == null) {
            throw new MemberDomainException(MemberErrorCode.INVALID_PASSWORD_HASH);
        }
        this.passwordHash = newPasswordHash;
    }
}
