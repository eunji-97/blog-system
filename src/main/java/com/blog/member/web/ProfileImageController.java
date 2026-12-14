package com.blog.member.web;

import com.blog.member.application.MemberService;
import com.blog.member.application.ProfileImageContent;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/profile-images")
@RequiredArgsConstructor
public class ProfileImageController {

    private static final long CACHE_MAX_AGE_DAYS = 365L;

    private final MemberService memberService;

    @GetMapping("/{fileName}")
    public ResponseEntity<byte[]> getProfileImage(@PathVariable String fileName) {
        ProfileImageContent content = memberService.loadProfileImage(fileName);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.imageType().getMediaType()))
                .cacheControl(
                        CacheControl.maxAge(CACHE_MAX_AGE_DAYS, TimeUnit.DAYS)
                                .cachePublic()
                                .immutable())
                .body(content.bytes());
    }
}
