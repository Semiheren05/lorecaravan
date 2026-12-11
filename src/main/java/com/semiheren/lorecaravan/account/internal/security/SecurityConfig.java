package com.semiheren.lorecaravan.account.internal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

import com.semiheren.lorecaravan.account.internal.service.AdminProperties;
import com.semiheren.lorecaravan.account.internal.service.AuthService;

/**
 * Stateless security: JWT/refresh cookies, CSRF (cookie repository + XOR handler), custom login entry point.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties({LoreSecurityProperties.class, AdminProperties.class})
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
            "/", "/hx/**", "/css/**", "/js/**", "/webjars/**", "/favicon.ico", "/error",
            "/actuator/health/**", "/actuator/info",
            "/register", "/login", "/verify-email", "/resend-verification",
            "/forgot-password", "/reset-password", "/u/**", "/logout"
    };

    private static final String[] CATALOG_PUBLIC_GET_PATHS = {
            "/games", "/games/*", "/games/*/builds", "/games/*/builds/*", "/games/*/recipes", "/games/*/recipes/*",
            "/games/*/wiki", "/games/*/wiki/*", "/games/*/wiki/category/*", "/games/*/wiki/*/history",
            "/games/*/wiki/*/revisions/*", "/games/*/wiki/*/diff",
            "/games/*/discussion", "/games/*/similar", "/engage/*/*/comments",
            "/media/*"
    };

    static final String CSP = "default-src 'self'; img-src 'self' data:; object-src 'none'; "
            + "base-uri 'self'; frame-ancestors 'none'; form-action 'self'";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService, AuthService authService,
            AuthCookies cookies,
            @Value("${springdoc.swagger-ui.enabled:false}") boolean swaggerEnabled) throws Exception {
        http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        // The token is rendered into the page (meta tag, hidden form field); the XOR handler
                        // masks it per response (BREACH) and accepts it from the header and the form parameter.
                        .csrfTokenRequestHandler(new XorCsrfTokenRequestAttributeHandler()))
                .headers(headers -> headers
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CSP)))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new LoginEntryPoint()))
                .addFilterAfter(new JwtCookieAuthenticationFilter(jwtService, authService, cookies),
                        SecurityContextHolderFilter.class)
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(PUBLIC_PATHS).permitAll();
                    auth.requestMatchers("/admin/**").hasRole("ADMIN");
                    auth.requestMatchers("/wiki/queue", "/wiki/queue/**").hasAnyRole("EDITOR", "MODERATOR", "ADMIN");
                    // catalog: member-only pages first, then the public read-only pages
                    auth.requestMatchers("/games/request", "/games/request/**", "/games/requests/**",
                            "/games/*/follow", "/games/*/unfollow",
                            "/games/*/builds/new", "/games/*/recipes/new", "/games/*/wiki/new").authenticated();
                    auth.requestMatchers(HttpMethod.GET, CATALOG_PUBLIC_GET_PATHS).permitAll();
                    if (swaggerEnabled) {
                        auth.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll();
                    }
                    auth.anyRequest().authenticated();
                });
        return http.build();
    }
}
