package ru.coworking.booking.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import ru.coworking.booking.security.JwtAuthenticationFilter;
import ru.coworking.booking.security.RestAccessDeniedHandler;
import ru.coworking.booking.security.RestAuthenticationEntryPoint;

/**
 * Правила доступа API: FR-1 (JWT) и FR-3 (создание брони только сотрудником).
 *
 * <p>Приложение не хранит сессии: каждый запрос аутентифицируется JWT из заголовка
 * {@code Authorization}. Открыты регистрация, вход, health-check и консоль H2 для
 * локальной отладки; остальные запросы требуют действующий токен.</p>
 */
@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/h2-console/**", "/error").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/bookings").hasRole("EMPLOYEE")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/bookings/*/cancel")
                        .hasRole("EMPLOYEE")
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookings/me").hasRole("EMPLOYEE")
                        .requestMatchers(HttpMethod.GET, "/api/v1/rooms", "/api/v1/rooms/*")
                        .authenticated()
                        .anyRequest().authenticated())
                .headers(headers -> headers
                        .frameOptions(frameOptions -> frameOptions.sameOrigin()))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
