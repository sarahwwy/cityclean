package com.cityclean.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.infra.audit.OperationLog;
import com.cityclean.infra.audit.OperationLogMapper;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.service.OrganizationService;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.security.context.SecurityContextHelper;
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
public class RbacService {

    private final SysPermissionMapper permissionMapper;
    private final SysRoleMapper roleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final OrganizationService organizationService;
    private final PlatformTenantService platformTenantService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final OperationLogMapper operationLogMapper;

    public List<SysPermission> listAllPermissions() {
        return permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .orderByAsc(SysPermission::getSortOrder));
    }

    /**
     * Seeds the 7 built-in roles defined in the PRD for a brand new tenant.
     * Returns the created TENANT_ADMIN role ID.
     */
    @Transactional
    public Long provisionBuiltinRoles(Long tenantId) {
        return TenantContextHolder.callWithTenant(tenantId, () -> {
            List<SysPermission> allPerms = listAllPermissions();
            Map<String, Long> permByCode = allPerms.stream()
                    .collect(Collectors.toMap(SysPermission::getPermCode, SysPermission::getId));

            Long adminRoleId = createBuiltinRole(tenantId, "TENANT_ADMIN", "老板 / 企业管理员", DataScopeType.ALL,
                    allPerms.stream().map(SysPermission::getPermCode).toList(), permByCode);

            createBuiltinRole(tenantId, "OPS_MANAGER", "运营经理", DataScopeType.ALL,
                    List.of("dashboard:view", "org:view", "crm:view", "home:view", "home:manage",
                            "commercial:view", "commercial:manage", "quality:inspect",
                            "complaint:view", "complaint:manage", "resource:view", "resource:manage",
                            "task:view", "task:dispatch", "task:accept", "workforce:view", "workforce:approve"),
                    permByCode);

            createBuiltinRole(tenantId, "CS_STAFF", "客服专员", DataScopeType.DEPT,
                    List.of("dashboard:view", "crm:view", "crm:manage", "home:view", "home:manage",
                            "complaint:view", "complaint:manage", "task:view"),
                    permByCode);

            createBuiltinRole(tenantId, "FINANCE", "财务专员", DataScopeType.ALL,
                    List.of("dashboard:view", "home:view", "commercial:view", "finance:view", "finance:manage"),
                    permByCode);

            createBuiltinRole(tenantId, "SUPERVISOR", "保洁主管", DataScopeType.TEAM,
                    List.of("dashboard:view", "org:view", "commercial:view", "quality:inspect",
                            "resource:view", "resource:manage",
                            "task:view", "task:dispatch", "task:accept", "workforce:view", "workforce:approve"),
                    permByCode);

            createBuiltinRole(tenantId, "CLEANER", "一线保洁员", DataScopeType.SELF,
                    List.of("task:view", "workforce:view"),
                    permByCode);

            return adminRoleId;
        });
    }

    private Long createBuiltinRole(Long tenantId,
                                   String code,
                                   String name,
                                   DataScopeType scope,
                                   List<String> permCodes,
                                   Map<String, Long> permByCode) {
        SysRole role = new SysRole();
        role.setTenantId(tenantId);
        role.setRoleCode(code);
        role.setRoleName(name);
        role.setDataScope(scope.name());
        role.setIsBuiltin(1);
        role.setStatus("ACTIVE");
        roleMapper.insert(role);

        for (String pc : permCodes) {
            Long pid = permByCode.get(pc);
            if (pid != null) {
                SysRolePermission rp = new SysRolePermission();
                rp.setTenantId(tenantId);
                rp.setRoleId(role.getId());
                rp.setPermissionId(pid);
                rolePermissionMapper.insert(rp);
            }
        }
        return role.getId();
    }

    public List<Map<String, Object>> listRolesWithPermissions() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        List<SysRolePermission> allRp = rolePermissionMapper.selectList(null);
        Map<Long, List<Long>> rolePermIds = allRp.stream()
                .collect(Collectors.groupingBy(SysRolePermission::getRoleId,
                        Collectors.mapping(SysRolePermission::getPermissionId, Collectors.toList())));

        List<Map<String, Object>> out = new ArrayList<>();
        for (SysRole role : roles) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", role.getId());
            m.put("roleCode", role.getRoleCode());
            m.put("roleName", role.getRoleName());
            m.put("dataScope", role.getDataScope());
            m.put("isBuiltin", role.getIsBuiltin());
            m.put("status", role.getStatus());
            m.put("permissionIds", rolePermIds.getOrDefault(role.getId(), List.of()));
            out.add(m);
        }
        return out;
    }

    @Transactional
    public SysRole createRole(String roleCode, String roleName, String dataScope, List<Long> permissionIds) {
        SysRole role = new SysRole();
        role.setRoleCode(roleCode.toUpperCase());
        role.setRoleName(roleName);
        role.setDataScope(StringUtils.hasText(dataScope) ? dataScope : DataScopeType.SELF.name());
        role.setIsBuiltin(0);
        role.setStatus("ACTIVE");
        roleMapper.insert(role);

        replaceRolePermissions(role.getId(), permissionIds);
        auditLogService.record("SYSTEM", "CREATE_ROLE", "ROLE", role.getId(), "新建角色 " + roleName + " (" + role.getDataScope() + ")");
        return role;
    }

    @Transactional
    public void updateRole(Long roleId, String roleName, String dataScope, List<Long> permissionIds) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) throw new BizException(ErrorCode.NOT_FOUND, "角色不存在");
        if (StringUtils.hasText(roleName)) role.setRoleName(roleName);
        if (StringUtils.hasText(dataScope)) role.setDataScope(dataScope);
        roleMapper.updateById(role);
        if (permissionIds != null) {
            replaceRolePermissions(roleId, permissionIds);
        }
        auditLogService.record("SYSTEM", "UPDATE_ROLE", "ROLE", roleId, "更新角色权限与数据范围: " + role.getDataScope());
    }

    private void replaceRolePermissions(Long roleId, List<Long> permissionIds) {
        rolePermissionMapper.delete(new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, roleId));
        if (permissionIds == null) return;
        Long tenantId = TenantContextHolder.getTenantId();
        for (Long pid : permissionIds) {
            SysRolePermission rp = new SysRolePermission();
            rp.setTenantId(tenantId);
            rp.setRoleId(roleId);
            rp.setPermissionId(pid);
            rolePermissionMapper.insert(rp);
        }
    }

    public List<Map<String, Object>> listTenantUsers() {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserType, "TENANT_USER")
                .orderByDesc(SysUser::getId));
        List<SysUserRole> userRoles = userRoleMapper.selectList(null);
        List<SysRole> roles = roleMapper.selectList(null);
        Map<Long, SysRole> roleMap = roles.stream().collect(Collectors.toMap(SysRole::getId, r -> r));
        Map<Long, List<SysRole>> rolesByUser = new HashMap<>();
        for (SysUserRole ur : userRoles) {
            SysRole r = roleMap.get(ur.getRoleId());
            if (r != null) {
                rolesByUser.computeIfAbsent(ur.getUserId(), k -> new ArrayList<>()).add(r);
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysUser u : users) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("phone", u.getPhone());
            m.put("realName", u.getRealName());
            m.put("employeeId", u.getEmployeeId());
            m.put("status", u.getStatus());
            m.put("roles", rolesByUser.getOrDefault(u.getId(), List.of()));
            out.add(m);
        }
        return out;
    }

    /**
     * Decoupled Identity Model: provision a login account for an existing employee archive.
     */
    @Transactional
    public SysUser provisionAccountForEmployee(Long employeeId, String username, String password, List<Long> roleIds) {
        Employee emp = organizationService.getEmployeeById(employeeId);
        if (emp.getUserId() != null) {
            throw new BizException(ErrorCode.CONFLICT, "该员工已开通系统登录账号");
        }
        String finalUsername = StringUtils.hasText(username) ? username.trim() : emp.getPhone();
        SysUser existing = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, finalUsername));
        if (existing != null) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已被占用: " + finalUsername);
        }

        SysUser user = new SysUser();
        user.setTenantId(SecurityContextHelper.getTenantId());
        user.setUsername(finalUsername);
        user.setPhone(emp.getPhone());
        user.setPasswordHash(passwordEncoder.encode(StringUtils.hasText(password) ? password : "Admin@123"));
        user.setRealName(emp.getFullName());
        user.setUserType("TENANT_USER");
        user.setEmployeeId(emp.getId());
        user.setStatus("ACTIVE");
        userMapper.insert(user);

        List<Long> targetRoleIds = roleIds;
        if (targetRoleIds == null || targetRoleIds.isEmpty()) {
            SysRole cleanerRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, "CLEANER"));
            if (cleanerRole != null) targetRoleIds = List.of(cleanerRole.getId());
        }
        if (targetRoleIds != null) {
            for (Long rid : targetRoleIds) {
                SysUserRole ur = new SysUserRole();
                ur.setTenantId(SecurityContextHelper.getTenantId());
                ur.setUserId(user.getId());
                ur.setRoleId(rid);
                userRoleMapper.insert(ur);
            }
        }
        organizationService.bindUserId(emp.getId(), user.getId());
        auditLogService.record("SYSTEM", "PROVISION_EMP_ACCOUNT", "EMPLOYEE", emp.getId(),
                "为员工 " + emp.getFullName() + " 开通账号 " + finalUsername);
        return user;
    }

    @Transactional
    public void updateUserRoles(Long userId, List<Long> roleIds, String status) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        if (StringUtils.hasText(status)) {
            user.setStatus(status);
            userMapper.updateById(user);
        }
        if (roleIds != null) {
            userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
            Long tenantId = SecurityContextHelper.getTenantId();
            for (Long rid : roleIds) {
                SysUserRole ur = new SysUserRole();
                ur.setTenantId(tenantId);
                ur.setUserId(userId);
                ur.setRoleId(rid);
                userRoleMapper.insert(ur);
            }
        }
        auditLogService.record("SYSTEM", "UPDATE_USER_ROLES", "USER", userId, "调整用户角色/状态");
    }

    public List<OperationLog> listAuditLogs() {
        return operationLogMapper.selectList(new LambdaQueryWrapper<OperationLog>()
                .orderByDesc(OperationLog::getId)
                .last("LIMIT 100"));
    }

    public List<SysPermission> getEffectiveMenus(Long tenantId, Set<String> rolePermCodes) {
        Set<String> enabledFeatures = platformTenantService.getEnabledFeatures(tenantId);
        return listAllPermissions().stream()
                .filter(p -> "MENU".equals(p.getPermType()))
                .filter(p -> rolePermCodes.contains(p.getPermCode()))
                .filter(p -> p.getFeatureCode() == null || enabledFeatures.contains(p.getFeatureCode()))
                .toList();
    }
}
