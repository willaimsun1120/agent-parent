package com.agentforge.agent.config;

import com.agentforge.agent.runtime.UserContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 用户身份注入过滤器：从 {@code X-User-Id} 请求头读取当前用户，写入 {@link UserContextHolder}。
 *
 * <p>生产环境该请求头应由网关在校验 JWT 后注入并剥离客户端伪造值。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 25)
public class UserContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String userId = request.getHeader("X-User-Id");
        if (userId != null && !userId.isBlank()) {
            UserContextHolder.set(userId.trim());
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            UserContextHolder.clear();
        }
    }
}
