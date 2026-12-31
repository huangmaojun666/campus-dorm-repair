package org.campusrepair.account.api;

import jakarta.servlet.http.HttpServletResponse;
import org.campusrepair.account.api.AccountDtos.SessionResponse;
import org.campusrepair.account.persistence.AccountStore;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.campusrepair.common.api.CommonDtos.ApiError;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableMethodSecurity
public class SessionSecurityConfiguration {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper mapper, AccountStore accounts) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/api/v1/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore((req, res, chain) -> {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.getPrincipal() instanceof SessionResponse identity
                        && !accounts.active(identity)) {
                    SecurityContextHolder.clearContext();
                    ((HttpServletRequest) req).getSession().invalidate();
                    unauthorized((HttpServletResponse) res, mapper);
                    return;
                }
                chain.doFilter(req, res);
            }, AuthorizationFilter.class)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> unauthorized(response, mapper))
                .accessDeniedHandler((request, response, exception) -> {
                    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                    if ((authentication == null || authentication instanceof AnonymousAuthenticationToken)
                        && !request.getServletPath().equals("/api/v1/auth/login")) {
                        unauthorized(response, mapper);
                    } else if (exception instanceof CsrfException) {
                        writeError(response, mapper, HttpStatus.FORBIDDEN, "CSRF_INVALID", "CSRF token is missing or invalid.");
                    } else {
                        writeError(response, mapper, HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied.");
                    }
                }));
        return http.build();
    }

    private void unauthorized(HttpServletResponse response, JsonMapper mapper) throws IOException {
        writeError(response, mapper, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Sign in to access this resource.");
    }

    private void writeError(
        HttpServletResponse response, JsonMapper mapper, HttpStatus status, String code, String message
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), new ApiError(code, message, List.of()));
    }
}
