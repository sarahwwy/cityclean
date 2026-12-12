package com.cityclean.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.enums.UserType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.security.jwt.JwtTokenProvider;
import com.cityclean.security.model.LoginUser;
import com.cityclean.system.entity.*;
import com.cityclean.system.mapper.*;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysPermissionMapper permissionMapper;
    private final EmployeeMapper employeeMapper;
    private final PlatformTenantService platformTenantService;
    private final RbacService rbacService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public Map<String, Object> platformLogin(String username, String password) {
        SysUser user = TenantContextHolder.callIgnoreTenant(() ->
                userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getTenantId, 0L)
                        .eq(SysUser::getUserType, UserType.PLATFORM_ADMIN.name())
                        .eq(SysUser::getUsername, username)));
        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "平台管理员账号或密码错误");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已停用");
        }
        LoginUser loginUser = LoginUser.builder()
                .userId(user.getId())
                .tenantId(0L)
                .tenantCode("platform")
                .username(user.getUsername())
                .realName(user.getRealName())
                .userType(UserType.PLATFORM_ADMIN)
                .dataScope(DataScopeType.ALL)
                .roles(Set.of("PLATFORM_ADMIN"))
                .permissions(Set.of("platform:all"))
                .features(Set.of())
                .build();
        String token = jwtTokenProvider.createToken(loginUser);
        return Map.of(
                "token", token,
                "user", loginUser
        );
    }

    public Map<String, Object> tenantLogin(String tenantCode, String account, String password) {
        if (!StringUtils.hasText(tenantCode) || !StringUtils.hasText(account) || !StringUtils.hasText(password)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请填写企业编码、账号与密码");
        }
        Tenant tenant = platformTenantService.findByCode(tenantCode.trim().toLowerCase());
        if (tenant == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "企业编码不存在: " + tenantCode);
        }
        if (!platformTenantService.isTenantActive(tenant.getId())) {
            throw new BizException(ErrorCode.TENANT_DISABLED, "该企业租户已停用或订阅已到期");
        }

        SysUser user = TenantContextHolder.callWithTenant(tenant.getId(), () ->
                userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUserType, UserType.TENANT_USER.name())
                        .and(w -> w.eq(SysUser::getUsername, account.trim())
                                .or().eq(SysUser::getPhone, account.trim()))));

        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号或密码错误");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "您的账号已被停用，请联系企业管理员");
        }
        return buildTenantAuthPayload(tenant, user);
    }

    /**
     * WeChat Mini Program wx.login() code exchange stub for production readiness.
     */
    public Map<String, Object> mobileWxLogin(String tenantCode, String wxCode, String phone) {
        Tenant tenant = platformTenantService.findByCode(tenantCode.trim().toLowerCase());
        if (tenant == null || !platformTenantService.isTenantActive(tenant.getId())) {
            throw new BizException(ErrorCode.TENANT_DISABLED, "企业租户不存在或不可用");
        }
        String mockOpenId = "wx_" + (StringUtils.hasText(wxCode) ? wxCode : "dev");
        SysUser user = TenantContextHolder.callWithTenant(tenant.getId(), () -> {
            SysUser found = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getWxOpenid, mockOpenId));
            if (found == null && StringUtils.hasText(phone)) {
                found = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getPhone, phone.trim()));
                if (found != null) {
                    found.setWxOpenid(mockOpenId);
                    userMapper.updateById(found);
                }
            }
            return found;
        });
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "未找到已绑定的员工账号，请先使用手机号和密码登录绑定");
        }
        return buildTenantAuthPayload(tenant, user);
    }

    @Transactional
    public Map<String, Object> registerTenant(String tenantCode,
                                              String companyName,
                                              String contactName,
                                              String contactPhone,
                                              String businessMode,
                                              String packageCode,
                                              String adminUsername,
                                              String adminPassword) {
        Tenant tenant = platformTenantService.createTenantWithSubscription(
                tenantCode, companyName, contactName, contactPhone,
                businessMode != null ? businessMode : ("BASIC".equalsIgnoreCase(packageCode) ? "HOME" : "BOTH"),
                packageCode != null ? packageCode : "BASIC",
                12);

        Long adminRoleId = rbacService.provisionBuiltinRoles(tenant.getId());

        SysUser adminUser = TenantContextHolder.callWithTenant(tenant.getId(), () -> {
            SysUser u = new SysUser();
            u.setTenantId(tenant.getId());
            u.setUsername(StringUtils.hasText(adminUsername) ? adminUsername.trim() : "admin");
            u.setPhone(contactPhone);
            u.setPasswordHash(passwordEncoder.encode(StringUtils.hasText(adminPassword) ? adminPassword : "Admin@123"));
            u.setRealName(contactName);
            u.setUserType(UserType.TENANT_USER.name());
            u.setStatus("ACTIVE");
            userMapper.insert(u);

            SysUserRole ur = new SysUserRole();
            ur.setTenantId(tenant.getId());
            ur.setUserId(u.getId());
            ur.setRoleId(adminRoleId);
            userRoleMapper.insert(ur);
            return u;
        });

        return buildTenantAuthPayload(tenant, adminUser);
    }

    public Map<String, Object> buildProfilePayload(LoginUser current) {
        if (current.getUserType() == UserType.PLATFORM_ADMIN) {
            return Map.of(
                    "user", current,
                    "menus", List.of(),
                    "features", List.of()
            );
        }
        Tenant tenant = platformTenantService.getById(current.getTenantId());
        SysUser user = TenantContextHolder.callWithTenant(tenant.getId(), () -> userMapper.selectById(current.getUserId()));
        if (user == null) throw new BizException(ErrorCode.UNAUTHORIZED);
        return buildTenantAuthPayload(tenant, user);
    }

    private Map<String, Object> buildTenantAuthPayload(Tenant tenant, SysUser user) {
        Set<String> enabledFeatures = platformTenantService.getEnabledFeatures(tenant.getId());

        return TenantContextHolder.callWithTenant(tenant.getId(), () -> {
            List<SysUserRole> userRoles = userRoleMapper.selectList(
                    new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, user.getId()));
            List<Long> roleIds = userRoles.stream().map(SysUserRole::getRoleId).toList();

            List<SysRole> roles = roleIds.isEmpty() ? List.of() : roleMapper.selectBatchIds(roleIds);
            Set<String> roleCodes = roles.stream().map(SysRole::getRoleCode).collect(Collectors.toCollection(LinkedHashSet::new));
            DataScopeType widestScope = resolveWidestDataScope(roles);

            Set<Long> permIds = roleIds.isEmpty() ? Set.of() : rolePermissionMapper.selectList(
                    new LambdaQueryWrapper<SysRolePermission>().in(SysRolePermission::getRoleId, roleIds))
                    .stream().map(SysRolePermission::getPermissionId).collect(Collectors.toSet());

            List<SysPermission> allPerms = permissionMapper.selectList(
                    new LambdaQueryWrapper<SysPermission>().orderByAsc(SysPermission::getSortOrder));

            // Effective permissions = Role permissions ∩ Tenant Package enabled features
            List<SysPermission> effectivePerms = allPerms.stream()
                    .filter(p -> permIds.contains(p.getId()))
                    .filter(p -> p.getFeatureCode() == null || enabledFeatures.contains(p.getFeatureCode()))
                    .toList();

            Set<String> effectivePermCodes = effectivePerms.stream()
                    .map(SysPermission::getPermCode).collect(Collectors.toCollection(LinkedHashSet::new));

            List<SysPermission> effectiveMenus = effectivePerms.stream()
                    .filter(p -> "MENU".equals(p.getPermType()))
                    .toList();

            Long deptId = null;
            Long teamId = null;
            if (user.getEmployeeId() != null) {
                Employee emp = employeeMapper.selectById(user.getEmployeeId());
                if (emp != null) {
                    deptId = emp.getDeptId();
                    teamId = emp.getTeamId();
                }
            }

            LoginUser loginUser = LoginUser.builder()
                    .userId(user.getId())
                    .tenantId(tenant.getId())
                    .tenantCode(tenant.getTenantCode())
                    .username(user.getUsername())
                    .realName(user.getRealName())
                    .userType(UserType.TENANT_USER)
                    .employeeId(user.getEmployeeId())
                    .deptId(deptId)
                    .teamId(teamId)
                    .dataScope(widestScope)
                    .roles(roleCodes)
                    .permissions(effectivePermCodes)
                    .features(enabledFeatures)
                    .build();

            String token = jwtTokenProvider.createToken(loginUser);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("token", token);
            payload.put("user", loginUser);
            payload.put("tenant", Map.of(
                    "id", tenant.getId(),
                    "tenantCode", tenant.getTenantCode(),
                    "companyName", tenant.getCompanyName(),
                    "businessMode", tenant.getBusinessMode(),
                    "geofenceRadiusMeters", tenant.getGeofenceRadiusMeters()
            ));
            payload.put("features", enabledFeatures);
            payload.put("menus", effectiveMenus);
            return payload;
        });
    }

    private DataScopeType resolveWidestDataScope(List<SysRole> roles) {
        if (roles.isEmpty()) return DataScopeType.SELF;
        int best = 3; // 0=ALL, 1=DEPT, 2=TEAM, 3=SELF
        for (SysRole r : roles) {
            if ("ALL".equals(r.getDataScope())) best = Math.min(best, 0);
            else if ("DEPT".equals(r.getDataScope())) best = Math.min(best, 1);
            else if ("TEAM".equals(r.getDataScope())) best = Math.min(best, 2);
        }
        return switch (best) {
            case 0 -> DataScopeType.ALL;
            case 1 -> DataScopeType.DEPT;
            case 2 -> DataScopeType.TEAM;
            default -> DataScopeType.SELF;
        };
    }
}
