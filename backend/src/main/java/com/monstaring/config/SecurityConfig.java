package com.monstaring.config;

import com.monstaring.http.ErrorResponse;
import com.monstaring.security.SessionStore;
import com.monstaring.security.TokenFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;

/**
 * Mọi endpoint /api đều cần đăng nhập, trừ đăng nhập và web khách. Quyền tối thiểu của từng endpoint
 * ghi bằng {@code @PreAuthorize("hasRole('...')")} ngay trên controller; MANAGER ⊇ CASHIER ⊇ ASSISTANT
 * được xử lý trong {@link TokenFilter}.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, SessionStore sessions, ErrorResponse errors,
                            UrlBasedCorsConfigurationSource cors) throws Exception {
        return http
                .cors(c -> c.configurationSource(cors))
                .csrf(AbstractHttpConfigurer::disable)   // token nằm trong header, không dùng cookie nên không bị CSRF
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        // GHTK gọi vào, tự kiểm tra bằng mã bảo mật trong CarrierController
                        .requestMatchers(HttpMethod.POST, "/api/carriers/ghtk/webhook").permitAll()
                        .requestMatchers("/api/shop/**", "/swagger", "/swagger/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> errors.write(res, 401,
                                req.getHeader("Authorization") == null ? "Chưa đăng nhập" : "Phiên đăng nhập hết hạn"))
                        .accessDeniedHandler((req, res, ex) -> errors.write(res, 403, ErrorResponse.forbidden())))
                .addFilterBefore(new TokenFilter(sessions), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    UrlBasedCorsConfigurationSource cors(@Value("${cors.allowed-origins}") List<String> origins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        config.setAllowedHeaders(List.of("Content-Type", "Authorization"));
        config.setMaxAge(Duration.ofHours(1));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
