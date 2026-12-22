package com.commute.api.common.config;

import com.commute.api.common.security.HttpCookieOAuth2AuthorizationRequestRepository;
import com.commute.api.common.security.JwtAccessDeniedHandler;
import com.commute.api.common.security.JwtAuthenticationEntryPoint;
import com.commute.api.common.security.JwtAuthenticationFilter;
import com.commute.api.common.security.OAuth2LoginFailHandler;
import com.commute.api.common.security.OAuth2LoginSuccessHandler;
import com.commute.api.common.security.PrincipalOauth2UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Spring Securityの設定クラス。
 * Configuration class for Spring Security.
 *
 * <p>
 * REST API向けにCSRFを無効化し、CORSおよび認可ルールを定義する。
 * Disables CSRF for REST APIs and defines CORS and authorization rules.
 * </p>
 *
 * @author Kim Gwangjin
 * @since 2026/09/27
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private final PrincipalOauth2UserService principalOauth2UserService;
    private final OAuth2LoginSuccessHandler oAuth2LoginSuccessHandler;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final OAuth2LoginFailHandler  oAuth2LoginFailHandler;
    private final HttpCookieOAuth2AuthorizationRequestRepository cookieOAuth2AuthorizationRequestRepository;


    /**
     * セキュリティフィルタチェーンを構築する。
     * Builds the security filter chain.
     *
     * @param http HttpSecurity設定オブジェクト / HttpSecurity configuration object
     * @return 構築したSecurityFilterChain / Built SecurityFilterChain
     * @throws Exception 設定構築時の例外 / Exception thrown during configuration
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable) // REST APIでは通常無効化 / Usually disabled for REST APIs
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/auth/login", "/api/auth/signup", "/api/auth/logout", "/oauth2/**", "/login/oauth2/**", "/error").permitAll()
                        .anyRequest().authenticated()
                ).
                oauth2Login(oauth2 -> oauth2
                        .userInfoEndpoint(userInfoEndpoint -> userInfoEndpoint
                                .userService(principalOauth2UserService))
                        .successHandler(oAuth2LoginSuccessHandler)
                        .failureHandler(oAuth2LoginFailHandler)
                        .authorizationEndpoint(auth -> auth.authorizationRequestRepository(cookieOAuth2AuthorizationRequestRepository))
                ).addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class
                ).exceptionHandling(exception -> exception
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler)
                )
            ;

        return http.build();
    }

    /**
     * CORS設定ソースを生成する。
     * Creates the CORS configuration source.
     *
     * @return CORS設定ソース / CORS configuration source
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(List.of("http://localhost:3000")); // Next.jsサーバアドレス / Next.js server address
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
