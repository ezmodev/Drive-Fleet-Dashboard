package com.drivefleet.api.config;

import com.drivefleet.api.security.CustomAccessDeniedHandler;
import com.drivefleet.api.security.CustomAuthenticationProvider;
import com.drivefleet.api.security.CustomBasicAuthenticationEntryPoint;
import com.drivefleet.api.security.LoginAttempts;
import com.drivefleet.api.security.filter.JWTTokenValidatorFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Who may call what is decided per endpoint with @PreAuthorize (dashboard endpoints: MANAGER/ADMIN,
 * driver-app endpoints: DRIVER); here only the public endpoints are opened.
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/v1/auth/login",
            "/api/v1/auth/logout",
            "/api/v1/auth/register",
            "/api/v1/auth/driver/login",
            "/api/v1/auth/driver/refresh",
            "/api/v1/auth/driver/logout",
            "/api-fleet/**",
            "/swagger-ui/**",
            "/fleet.html",
            "/actuator/health",
            "/actuator/health/**"
    };

    private final JWTTokenValidatorFilter jwtTokenValidatorFilter;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        // 401 for a missing/invalid token, 403 for an authenticated user without permission
                        .authenticationEntryPoint(new CustomBasicAuthenticationEntryPoint(objectMapper))
                        .accessDeniedHandler(new CustomAccessDeniedHandler(objectMapper)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers("/api/v1/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(jwtTokenValidatorFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** The JWT filter is a @Component; keep Boot from also registering it as a plain servlet filter. */
    @Bean
    public FilterRegistrationBean<JWTTokenValidatorFilter> jwtFilterRegistration(JWTTokenValidatorFilter filter) {
        FilterRegistrationBean<JWTTokenValidatorFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                       PasswordEncoder passwordEncoder,
                                                       LoginAttempts loginAttempts) {
        return new ProviderManager(new CustomAuthenticationProvider(userDetailsService, passwordEncoder, loginAttempts));
    }
}
