package com.commute.api.common.security;

import com.commute.api.domain.user.entity.User;
import com.commute.api.domain.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PrincipalOauth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);

        String provider = userRequest.getClientRegistration().getRegistrationId();
        String email = oAuth2User.getAttribute("email");
        String providerId = oAuth2User.getAttribute("sub");
        boolean isEmailVerified = Boolean.TRUE.equals(oAuth2User.getAttribute("email_verified"));

        if(!isEmailVerified) {
            throw new OAuth2AuthenticationException("Email is not verified");
        }

        Optional<User> existingOpt =  userRepository.findByProviderAndProviderId(provider, providerId);

        if(existingOpt.isPresent()) {
            User existingUser = existingOpt.get();
            existingUser.setLastLoginAt(Instant.now());
            userRepository.save(existingUser);
            return PrincipalDetails.ofLogin(existingUser, oAuth2User.getAttributes());
        }

        Optional<User> existingEmail = userRepository.findByUserEmail(email);

        if(existingEmail.isPresent()) {
            User existingUser = existingEmail.get();
            return PrincipalDetails.ofLinkRequired(existingUser, provider, providerId, oAuth2User.getAttributes());
        } else {
            User saveUser = new User();
            saveUser.setUserEmail(email);
            saveUser.setProvider(provider);
            saveUser.setProviderId(providerId);
            saveUser.setLastLoginAt(Instant.now());
            saveUser.setPasswordHash(null);
            saveUser.setRole("USER");
            User savedUser = userRepository.save(saveUser);
            return PrincipalDetails.ofLogin(savedUser, oAuth2User.getAttributes());
        }
    }

}
