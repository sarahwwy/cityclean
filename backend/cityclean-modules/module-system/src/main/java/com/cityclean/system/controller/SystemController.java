package com.cityclean.system.controller;

import com.cityclean.common.api.Result;
import com.cityclean.infra.audit.OperationLog;
import com.cityclean.system.entity.SysPermission;
import com.cityclean.system.entity.SysRole;
import com.cityclean.system.entity.SysUser;
import com.cityclean.system.service.RbacService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/system")
@RequiredArgsConstructor
public class SystemController {

    private final RbacService rbacService;

    @GetMapping("/permissions")
    public Result<List<SysPermission>> listPermissions() {
        return Result.ok(rbacService.listAllPermissions());
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('system:view')")
    public Result<List<Map<String, Object>>> listRoles() {
        return Result.ok(rbacService.listRolesWithPermissions());
    }

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<SysRole> createRole(@RequestBody RoleReq req) {
        return Result.ok(rbacService.createRole(req.getRoleCode(), req.getRoleName(), req.getDataScope(), req.getPermissionIds()));
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<Void> updateRole(@PathVariable Long id, @RequestBody RoleReq req) {
        rbacService.updateRole(id, req.getRoleName(), req.getDataScope(), req.getPermissionIds());
        return Result.ok();
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('system:view')")
    public Result<List<Map<String, Object>>> listUsers() {
        return Result.ok(rbacService.listTenantUsers());
    }

    @PostMapping("/employees/{employeeId}/account")
    @PreAuthorize("hasAuthority('system:manage') or hasAuthority('org:manage')")
    public Result<SysUser> provisionEmployeeAccount(@PathVariable Long employeeId, @RequestBody AccountReq req) {
        return Result.ok(rbacService.provisionAccountForEmployee(
                employeeId, req.getUsername(), req.getPassword(), req.getRoleIds()));
    }

    @PutMapping("/users/{userId}")
    @PreAuthorize("hasAuthority('system:manage')")
    public Result<Void> updateUser(@PathVariable Long userId, @RequestBody UserUpdateReq req) {
        rbacService.updateUserRoles(userId, req.getRoleIds(), req.getStatus());
        return Result.ok();
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAuthority('system:view')")
    public Result<List<OperationLog>> auditLogs() {
        return Result.ok(rbacService.listAuditLogs());
    }

    @Data
    public static class RoleReq {
        private String roleCode;
        private String roleName;
        private String dataScope;
        private List<Long> permissionIds;
    }

    @Data
    public static class AccountReq {
        private String username;
        private String password;
        private List<Long> roleIds;
    }

    @Data
    public static class UserUpdateReq {
        private List<Long> roleIds;
        private String status;
    }
}
