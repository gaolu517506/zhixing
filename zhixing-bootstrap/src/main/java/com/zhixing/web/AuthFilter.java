package com.zhixing.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.common.AuthTokenException;
import com.zhixing.common.ErrorCode;
import com.zhixing.common.IErrorCode;
import com.zhixing.common.Result;
import com.zhixing.common.auth.AuthContext;
import com.zhixing.common.auth.CurrentUser;
import com.zhixing.service.AuthService;
import com.zhixing.service.TokenResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 认证过滤器（02-技术方案 §B1 校验链）：Bearer 明文 token → 会话校验（AuthService）→
 * 未命中且存在线 B 的 TokenResolver 时走开放 API token → AuthContext 注入，finally 清除
 * （线程池复用下漏清会把身份泄漏给下一个请求，契约级要求）。
 *
 * <p>白名单仅：/api/health、/api/auth/login、/api/auth/setup、/api/auth/setup-status
 * （首启向导，F-08 收敛为精确集合）、actuator health；CORS 预检（OPTIONS）不拦。
 * 含「..」段（含编码变体）的路径不进白名单，一律落到认证判定。白名单之外的任何请求
 * 无有效凭据一律 HTTP 401 + A0005（v2.0 认证段显式引入真实状态码，Result 业务码协议
 * 不变；A0007 配额超限按 429 翻译）。
 *
 * <p>token 主语判定顺序（§B5）：先查 WEB 会话未命中 → 再查 api_token（线 B 实现落位后生效，
 * 未落位时 ObjectProvider 为空、API token 一律 401）。
 *
 * <p>ERROR/ASYNC dispatch 不过滤：异常转发与 SSE 异步完成不重复鉴权（上下文已清除，
 * 二次过滤会把已完成鉴权的请求误判 401）。
 */
@Slf4j
@Component
public class AuthFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /** 精确白名单路径（F-08，T9-1：/api/auth/setup* 前缀匹配收敛为精确集合——
     * /api/auth/setupxyz 等前缀搭车路径一律进入认证判定）。 */
    private static final List<String> WHITELIST = List.of(
            "/api/health",
            "/api/auth/login",
            "/api/auth/setup",
            "/api/auth/setup-status",
            "/actuator/health");

    private final AuthService authService;

    private final ObjectProvider<TokenResolver> tokenResolverProvider;

    private final ObjectMapper objectMapper;

    public AuthFilter(AuthService authService, ObjectProvider<TokenResolver> tokenResolverProvider,
                      ObjectMapper objectMapper) {
        this.authService = authService;
        this.tokenResolverProvider = tokenResolverProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        // F-08（T9-1）防穿越（取严格侧）：原始或解码后含「..」段（含 %2e%2e 等编码形态）
        // 的请求一律不放行白名单——落到认证判定（未凭据即 401），白名单精确匹配
        return !containsParentSegment(path) && WHITELIST.contains(path);
    }

    /**
     * 路径穿越判定：对原始 URI 与 URL 解码结果各查一次「..」——解码兜住
     * %2e%2e / %2E%2E / ..%2f 等编码变体；解码失败按可疑处理（严格侧）。
     * 业务白名单路径不含「..」，误杀面为零。
     */
    private static boolean containsParentSegment(String uri) {
        if (uri == null || uri.contains("..")) {
            return uri != null;
        }
        try {
            return java.net.URLDecoder.decode(uri, StandardCharsets.UTF_8).contains("..");
        } catch (Exception e) {
            return true;
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        CurrentUser user;
        try {
            user = resolve(request, response);
        } catch (Exception e) {
            // 校验链自身的故障（如 DB 不可用）：500 如实上报，不伪装成 401 让用户反复重试密码
            log.error("认证校验链异常 path={}", request.getRequestURI(), e);
            if (!response.isCommitted()) {
                writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, ErrorCode.SERVER_ERROR);
            }
            return;
        }
        if (user == null) {
            return; // resolve 已写 401/429 响应
        }
        try {
            AuthContext.set(user);
            filterChain.doFilter(request, response);
        } finally {
            AuthContext.clear();
        }
    }

    /**
     * 凭据解析：命中返回主体；未命中写 401 返回 null；命中但配额超限（线 B）写 429 返回 null。
     */
    private CurrentUser resolve(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String header = request.getHeader("Authorization");
        String rawToken = header != null && header.startsWith(BEARER_PREFIX)
                ? header.substring(BEARER_PREFIX.length()).trim()
                : null;
        if (rawToken == null || rawToken.isEmpty()) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED);
            return null;
        }
        CurrentUser user = authService.validate(rawToken);
        if (user == null) {
            TokenResolver resolver = tokenResolverProvider.getIfAvailable();
            if (resolver != null) {
                try {
                    user = resolver.resolve(rawToken);
                } catch (AuthTokenException e) {
                    // 命中但日配额用尽（A0007）：不吞真实 429 语义（§B5）
                    log.warn("API token 配额超限 path={}", request.getRequestURI());
                    writeError(response, 429, e.errorCode());
                    return null;
                }
            }
        }
        if (user == null) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED);
            return null;
        }
        return user;
    }

    private void writeError(HttpServletResponse response, int status, IErrorCode errorCode) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(errorCode)));
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }
}
