package com.commute.api.domain.user.service;

import com.commute.api.common.security.JwtTokenProvider;
import com.commute.api.domain.user.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthTokenService {

    @Value("${jwt.expiration}")
    private long validityInSeconds;

    private final JwtTokenProvider jwtTokenProvider;

    public void issueTokenAndSetCookie(User user, HttpServletResponse response) {
        String accessToken = jwtTokenProvider.createToken(user.getId(), user.getUserEmail(), user.getRole());

        ResponseCookie responseCookie = ResponseCookie.from("access_token", accessToken)
                .httpOnly(true)
                .secure(false) // 배포 시 true
                .path("/")
                .maxAge(validityInSeconds*1000L)
                .sameSite("Lax")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, responseCookie.toString());
    }
}
