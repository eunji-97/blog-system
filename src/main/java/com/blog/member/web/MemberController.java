package com.blog.member.web;

import com.blog.member.application.MemberResult;
import com.blog.member.application.MemberService;
import com.blog.member.web.request.ChangeNicknameRequest;
import com.blog.member.web.request.ChangePasswordRequest;
import com.blog.member.web.request.RegisterMemberRequest;
import com.blog.member.web.request.WithdrawMemberRequest;
import com.blog.member.web.response.MemberResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @PostMapping
    public ResponseEntity<MemberResponse> register(
            @Valid @RequestBody RegisterMemberRequest request) {
        MemberResult result =
                memberService.register(request.email(), request.rawPassword(), request.nickname());
        return ResponseEntity.status(HttpStatus.CREATED).body(MemberResponse.from(result));
    }

    @GetMapping("/me")
    public ResponseEntity<MemberResponse> getMe(@AuthenticationPrincipal Long memberId) {
        MemberResult result = memberService.findById(memberId);
        return ResponseEntity.ok(MemberResponse.from(result));
    }

    @PatchMapping("/me/nickname")
    public ResponseEntity<MemberResponse> changeNickname(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody ChangeNicknameRequest request) {
        MemberResult result = memberService.changeNickname(memberId, request.nickname());
        return ResponseEntity.ok(MemberResponse.from(result));
    }

    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody ChangePasswordRequest request) {
        memberService.changePassword(
                memberId, request.currentRawPassword(), request.newRawPassword());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> withdraw(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody WithdrawMemberRequest request) {
        memberService.withdraw(memberId, request.currentRawPassword());
        return ResponseEntity.noContent().build();
    }
}
