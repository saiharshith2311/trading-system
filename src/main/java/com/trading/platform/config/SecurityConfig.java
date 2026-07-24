package com.trading.platform.config;

import com.trading.platform.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * SPRING SECURITY CONFIGURATION
 * ═══════════════════════════════════════════════════════════════════════════════
 * 
 * This class configures how Spring Security handles authentication and
 * authorization.
 * 
 * KEY CONCEPTS:
 * 
 * 1. @Configuration - Tells Spring this class contains bean definitions
 * 2. @EnableWebSecurity - Enables Spring Security's web security support
 * 3. SecurityFilterChain - The security filter that processes HTTP requests
 * 4. PasswordEncoder - Hashes passwords (never store plain text passwords!)
 * 
 * SECURITY FLOW:
 * 
 * HTTP Request → Security Filter Chain → Check Permissions → Allow/Deny
 * 
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UserDetailsService userDetailsService;

    /**
     * Endpoints that should be publicly accessible (no authentication required)
     */
    private static final String[] PUBLIC_ENDPOINTS = {
            // Swagger / OpenAPI Documentation
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/v3/api-docs/**",
            "/api-docs/**",

            // Actuator endpoints (health checks, metrics)
            "/actuator/**",

            // H2 Console (for development only!)
            "/h2-console/**",

            // Authentication endpoints (login, register)
            "/auth/**",

            // Error endpoint (Spring's default error handler)
            "/error",

            // WebSocket endpoints (for real-time price streaming)
            "/ws/**",

            // Public API endpoints
            "/public/**",

            // Static resources (Frontend)
            "/",
            "/index.html",
            "/*.html",
            "/*.css",
            "/*.js",
            "/*.ico",
            "/static/**",
            "/assets/**"
    };

    /**
     * Configures the security filter chain.
     * 
     * This method defines:
     * - Which endpoints are public vs protected
     * - How to handle authentication
     * - Session management policy
     * - CSRF protection settings
     * 
     * @param http The HttpSecurity object to configure
     * @return The configured SecurityFilterChain
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // ─────────────────────────────────────────────────────────────
                // CORS (Cross-Origin Resource Sharing)
                // ─────────────────────────────────────────────────────────────
                // Allow requests from any origin (for development)
                .cors(cors -> cors.configurationSource(request -> {
                    var config = new org.springframework.web.cors.CorsConfiguration();
                    config.setAllowedOrigins(java.util.List.of("*"));
                    config.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
                    config.setAllowedHeaders(java.util.List.of("*"));
                    return config;
                }))

                // ─────────────────────────────────────────────────────────────
                // CSRF (Cross-Site Request Forgery) Protection
                // ─────────────────────────────────────────────────────────────
                // Disabled for now because:
                // 1. We're building a REST API (stateless)
                // 2. We'll use JWT tokens instead
                // In production with web forms, you might want CSRF enabled
                .csrf(AbstractHttpConfigurer::disable)

                // ─────────────────────────────────────────────────────────────
                // Frame Options (for H2 Console)
                // ─────────────────────────────────────────────────────────────
                // H2 Console uses iframes, so we need to allow same-origin frames
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin))

                // ─────────────────────────────────────────────────────────────
                // Authorization Rules
                // ─────────────────────────────────────────────────────────────
                .authorizeHttpRequests(auth -> auth
                        // Allow public endpoints without authentication
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()

                        // All other endpoints require authentication
                        .anyRequest().authenticated())

                // ─────────────────────────────────────────────────────────────
                // Session Management
                // ─────────────────────────────────────────────────────────────
                // STATELESS: Don't create HTTP sessions
                // We'll use JWT tokens for authentication instead
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        // Build and return the security filter chain
        return http.build();
    }

    /**
     * Password Encoder Bean
     * 
     * BCrypt is the recommended password hashing algorithm because:
     * 1. It's slow by design (prevents brute force attacks)
     * 2. Includes salt automatically (prevents rainbow table attacks)
     * 3. Strength can be adjusted
     * 
     * NEVER store passwords in plain text!
     * 
     * Example:
     * Plain: "password123"
     * Hashed: "$2a$10$N9qo8uLOickgx2ZMRZoMy..."
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration)
            throws Exception {
        return authenticationConfiguration.getAuthenticationManager();

    }
}
