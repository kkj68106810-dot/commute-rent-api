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
import java.time.LocalDateTime;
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

        Optional<User> existingOpt =  userRepository.findByUserEmail(email);


        if(existingOpt.isPresent()) {
            User existingUser = existingOpt.get();
            if(existingUser.getProvider().equals(provider)) {
                existingUser.setLastLoginAt(Instant.now());
                return PrincipalDetails.ofLogin(existingUser, oAuth2User.getAttributes());
            }
            return PrincipalDetails.ofLinkRequired(existingUser, provider, providerId, oAuth2User.getAttributes());
        }

        User saveUser = new User();
        saveUser.setUserEmail(email);
        saveUser.setProvider(provider);
        saveUser.setLastLoginAt(Instant.now());
        saveUser.setProviderId(providerId);
        saveUser.setLastLoginAt(Instant.now());
        saveUser.setPasswordHash(null);
        saveUser.setRole("USER");
        User savedUser = userRepository.save(saveUser);
        return PrincipalDetails.ofLogin(savedUser, oAuth2User.getAttributes());
    }

}
