package com.cityclean.security.jwt;

import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.enums.UserType;
import com.cityclean.security.model.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class JwtTokenProvider {

    private final SecretKey secretKey;
    private final long expirationHours;

    public JwtTokenProvider(
            @Value("${cityclean.jwt.secret:CityClean-SaaS-Super-Secret-JWT-Signing-Key-2026-AtLeast32Bytes!}") String secret,
            @Value("${cityclean.jwt.expiration-hours:24}") long expirationHours) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationHours = expirationHours;
    }

    public String createToken(LoginUser user) {
        Instant now = Instant.now();
        Instant exp = now.plus(expirationHours, ChronoUnit.HOURS);

        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", user.getUserId());
        claims.put("tid", user.getTenantId());
        claims.put("tcode", user.getTenantCode());
        claims.put("uname", user.getUsername());
        claims.put("rname", user.getRealName());
        claims.put("utype", user.getUserType().name());
        claims.put("eid", user.getEmployeeId());
        claims.put("did", user.getDeptId());
        claims.put("teamId", user.getTeamId());
        claims.put("dscope", user.getDataScope() != null ? user.getDataScope().name() : DataScopeType.SELF.name());
        claims.put("roles", user.getRoles() != null ? new ArrayList<>(user.getRoles()) : List.of());
        claims.put("perms", user.getPermissions() != null ? new ArrayList<>(user.getPermissions()) : List.of());
        claims.put("feats", user.getFeatures() != null ? new ArrayList<>(user.getFeatures()) : List.of());

        return Jwts.builder()
                .subject(String.valueOf(user.getUserId()))
                .claims(claims)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(secretKey)
                .compact();
    }

    @SuppressWarnings("unchecked")
    public LoginUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        return LoginUser.builder()
                .userId(toLong(claims.get("uid")))
                .tenantId(toLong(claims.get("tid")))
                .tenantCode(claims.get("tcode", String.class))
                .username(claims.get("uname", String.class))
                .realName(claims.get("rname", String.class))
                .userType(UserType.valueOf(claims.get("utype", String.class)))
                .employeeId(toLong(claims.get("eid")))
                .deptId(toLong(claims.get("did")))
                .teamId(toLong(claims.get("teamId")))
                .dataScope(DataScopeType.valueOf(claims.get("dscope", String.class)))
                .roles(toStringSet(claims.get("roles")))
                .permissions(toStringSet(claims.get("perms")))
                .features(toStringSet(claims.get("feats")))
                .build();
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.longValue();
        return Long.valueOf(value.toString());
    }

    @SuppressWarnings("unchecked")
    private Set<String> toStringSet(Object value) {
        if (value instanceof Collection<?> col) {
            Set<String> set = new HashSet<>();
            for (Object item : col) {
                if (item != null) set.add(item.toString());
            }
            return set;
        }
        return Set.of();
    }
}
