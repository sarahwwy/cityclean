package com.cityclean.security.filter;

import com.cityclean.common.api.Result;
import com.cityclean.common.enums.UserType;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.security.jwt.JwtTokenProvider;
import com.cityclean.security.model.LoginUser;
import com.cityclean.tenant.context.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String authHeader = request.getHeader("Authorization");
            if (StringUtils.hasText(authHeader) && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7).trim();
                try {
                    LoginUser loginUser = jwtTokenProvider.parseToken(token);
                    String path = request.getRequestURI();

                    // Strict boundary: Platform Admin vs Tenant User endpoints
                    if (path.startsWith("/api/v1/platform/") && loginUser.getUserType() != UserType.PLATFORM_ADMIN) {
                        writeError(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN.getCode(),
                                "仅 SaaS 平台管理员可访问平台管理接口");
                        return;
                    }
                    if ((path.startsWith("/api/v1/tenant/") || path.startsWith("/api/v1/mp/"))
                            && (loginUser.getUserType() != UserType.TENANT_USER || loginUser.getTenantId() == null)) {
                        writeError(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN.getCode(),
                                "需要有效企业租户身份访问此接口");
                        return;
                    }

                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    authorities.add(new SimpleGrantedAuthority("TYPE_" + loginUser.getUserType().name()));
                    if (loginUser.getRoles() != null) {
                        loginUser.getRoles().forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
                    }
                    if (loginUser.getPermissions() != null) {
                        loginUser.getPermissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
                    }

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(loginUser, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    if (loginUser.getUserType() == UserType.PLATFORM_ADMIN) {
                        TenantContextHolder.setIgnoreTenant(true);
                    } else {
                        TenantContextHolder.setTenantId(loginUser.getTenantId());
                        TenantContextHolder.setIgnoreTenant(false);
                    }
                } catch (Exception ex) {
                    log.debug("Invalid JWT token: {}", ex.getMessage());
                    writeError(response, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getCode(),
                            "登录凭证无效或已过期，请重新登录");
                    return;
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private void writeError(HttpServletResponse response, int status, int code, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
    }
}
