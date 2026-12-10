package com.campus.config;

import com.campus.common.JwtAuthFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * JWT + RBAC 安全配置：越权统一拦截（PRD 12.2）。
 * 无权限路由直接 404（降低越权探测），由 JwtAuthFilter 注入 LoginUser 后交 @ss.hasPerm 判定。
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtFilter) throws Exception {
        http.csrf(csrf -> csrf.disable())
            // 在线预览用同源 iframe 内嵌 PDF（素材/讲义），放开 DENY 为 SAMEORIGIN
            .headers(h -> h.frameOptions(f -> f.sameOrigin()))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/login", "/api/members/register", "/api/members/teams", "/actuator/health", "/api/agent-tasks/internal/**").permitAll()
                // 在线浏览：img/video/iframe 无法携带 Authorization 头，改由短期签名票据校验（MediaTicketService）
                .requestMatchers("/api/media/material/*/content", "/api/media/material/*/preview",
                                 "/api/media/work/*/preview",
                                 "/api/media/textbook/*/content", "/api/media/textbook/*/preview",
                                 "/api/media/courseware/*/content", "/api/media/courseware/*/preview").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(jwtFilter,
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
