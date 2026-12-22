package com.commute.api.common.security;

import com.commute.api.domain.user.dto.AuthDto;
import com.commute.api.domain.user.entity.User;
import com.commute.api.domain.user.service.AuthTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.HttpHeaders;
import java.security.Principal;

@Component
@RequiredArgsConstructor
public class OAuth2LoginSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final AuthTokenService authTokenService;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) throws IOException {
        PrincipalDetails principalDetails = (PrincipalDetails) authentication.getPrincipal();

        if (principalDetails.isLinkRequired()) {
            authTokenService.issueTokenAndSetCookie(
                    principalDetails.getUser(),
                    response
            );
            response.sendRedirect("http://localhost:3000/login?error=email_exists");
            return;
        }

        // 2. 일반 소셜 로그인 또는 신규 자동 회원가입 완료 -> 정식 Access Token 쿠키 발급
        authTokenService.issueTokenAndSetCookie(principalDetails.getUser(), response);
        response.sendRedirect("http://localhost:3000/");
    }


}
