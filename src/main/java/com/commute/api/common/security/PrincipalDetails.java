package com.commute.api.common.security;

import com.commute.api.domain.user.entity.User; // 실제 User 엔티티 경로로 수정
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;

@Getter
public class PrincipalDetails implements UserDetails, OAuth2User {

    private final User user;
    private final Map<String, Object> attributes;

    // 기존 local 계정에 소셜 연동 확인이 필요한 경우 사용
    private final boolean linkRequired;
    private final String pendingProvider;
    private final String pendingProviderId;

    private PrincipalDetails(
            User user,
            Map<String, Object> attributes,
            boolean linkRequired,
            String pendingProvider,
            String pendingProviderId
    ) {
        this.user = user;
        this.attributes = attributes != null ? attributes : Collections.emptyMap();
        this.linkRequired = linkRequired;
        this.pendingProvider = pendingProvider;
        this.pendingProviderId = pendingProviderId;
    }

    /** 1. 일반(로컬) 로그인용 (UserDetailsService / JWT 필터) */
    public static PrincipalDetails ofLocal(User user) {
        return new PrincipalDetails(user, Collections.emptyMap(), false, null, null);
    }

    /** 2. 소셜 로그인 성공 / 신규 자동 가입용 */
    public static PrincipalDetails ofLogin(User user, Map<String, Object> attributes) {
        return new PrincipalDetails(user, attributes, false, null, null);
    }

    /** 3. 기존 로컬 계정 발견 -> 연동 확인 필요 상태용 */
    public static PrincipalDetails ofLinkRequired(
            User user,
            String pendingProvider,
            String pendingProviderId,
            Map<String, Object> attributes
    ) {
        return new PrincipalDetails(user, attributes, true, pendingProvider, pendingProviderId);
    }

    // ================= 편의 메서드 =================

    public Long getUserId() {
        return user.getId();
    }

    public String getEmail() {
        return user.getUserEmail();
    }

    public String getRole() {
        return user.getRole();
    }

    // ================= 공통 (권한) =================

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // DB role 컬럼 기본값이 'USER'이므로 Spring Security 규칙에 맞게 'ROLE_' 접두사 부여
        String role = user.getRole();
        String authority = role.startsWith("ROLE_") ? role : "ROLE_" + role;
        return Collections.singletonList(new SimpleGrantedAuthority(authority));
    }

    // ================= UserDetails 구현 =================

    @Override
    public String getPassword() {
        return user.getPasswordHash();
    }

    @Override
    public String getUsername() {
        return user.getUserEmail();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    // ================= OAuth2User 구현 =================

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public String getName() {
        return String.valueOf(user.getId());
    }
}