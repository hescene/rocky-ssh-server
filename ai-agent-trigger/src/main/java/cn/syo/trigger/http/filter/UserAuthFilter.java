package cn.syo.trigger.http.filter;

import cn.syo.api.response.Response;
import cn.syo.domain.user.context.AuthContext;
import cn.syo.domain.user.service.auth.impl.JwtTokenService;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Null;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Set;

import static cn.syo.types.exception.ExceptionCause.TOKEN_EXPIRES_ERROR;

/**
 * @author syo
 * @description 用户认证过滤器
 * @date 2026-11-08 22:34
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UserAuthFilter extends OncePerRequestFilter {

    private static final String PREFIX = "/ai-agent/api/v1";

    // 仅登录/注册/刷新令牌放行；其余业务接口（含模型配置与切换）一律要求携带有效登录令牌
    private static final Set<String> REQ_WHITE_LIST = Set.of(
            "/ai-agent/api/v1/auth/login",
            "/ai-agent/api/v1/auth/register",
            "/ai-agent/api/v1/auth/refresh_token"
    );

    @Resource
    private JwtTokenService jwtTokenService;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();

        // 非业务接口、白名单接口、预检请求直接放行
        if (!path.startsWith(PREFIX)
        || REQ_WHITE_LIST.contains(path)
        || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return ;
        }

        // 获取头部的token信息
        String head = request.getHeader("Authorization");
        String token = head != null && head.startsWith("Bearer ") ?
                head.substring(7).trim() : null;

        // 校验令牌，未携带或无效均返回 401
        if (token == null || token.isEmpty()) {
            writeUnauthorized(response);
            return ;
        }
        var principal = jwtTokenService.verify(token);
        if (principal.isEmpty()) {
            writeUnauthorized(response);
            return ;
        }

        // 获取成功则将用户ID存放在线程上下文
        AuthContext.set(principal.get().getUserId());
        try {
            filterChain.doFilter(request, response);
        } finally {
            AuthContext.clear();
        }
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Response.<Null>builder()
                .code(TOKEN_EXPIRES_ERROR.code())
                .info(TOKEN_EXPIRES_ERROR.msg())
                .data(null)
                .build()));
    }
}
