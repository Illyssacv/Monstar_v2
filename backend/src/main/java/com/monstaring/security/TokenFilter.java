package com.monstaring.security;

import com.monstaring.http.RequestLog;
import com.monstaring.model.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;

/** Đổi header "Authorization: Bearer token" thành người dùng đang đăng nhập (principal là {@link Session}). */
public class TokenFilter extends OncePerRequestFilter {

    private final SessionStore sessions;

    public TokenFilter(SessionStore sessions) { this.sessions = sessions; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            sessions.find(header.substring(7).trim()).ifPresent(TokenFilter::authenticate);
        }
        chain.doFilter(request, response);
    }

    /**
     * Cấp luôn các vai trò thấp hơn: quản lý làm được mọi việc của thu ngân và phụ việc.
     * Chưa đổi mật khẩu bắt buộc thì chưa cấp vai trò nào.
     */
    private static void authenticate(Session s) {
        var authorities = Arrays.stream(Role.values()).filter(r -> !s.mustChangePassword() && s.role().atLeast(r))
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r.name())).toList();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(s, null, authorities));
        SecurityContextHolder.setContext(context);
        RequestLog.setUser(s.username());
    }
}
