package com.blog.auth.infrastructure;

import com.blog.auth.domain.AuthErrorCode;
import com.blog.auth.domain.AuthException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class JwtAuthenticationFilter extends OncePerRequestFilter {

    static final String AUTH_ERROR_CODE_ATTRIBUTE = "authErrorCode";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorizationHeader != null) {
            authenticate(authorizationHeader, request);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String authorizationHeader, HttpServletRequest request) {
        if (!authorizationHeader.startsWith(BEARER_PREFIX)) {
            request.setAttribute(AUTH_ERROR_CODE_ATTRIBUTE, AuthErrorCode.INVALID_TOKEN);
            return;
        }
        String accessToken = authorizationHeader.substring(BEARER_PREFIX.length());
        try {
            Long memberId = jwtTokenProvider.extractMemberId(accessToken);
            UsernamePasswordAuthenticationToken authentication =
                    UsernamePasswordAuthenticationToken.authenticated(
                            memberId, null, Collections.emptyList());
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (AuthException exception) {
            SecurityContextHolder.clearContext();
            request.setAttribute(AUTH_ERROR_CODE_ATTRIBUTE, exception.getErrorCode());
        }
    }
}
