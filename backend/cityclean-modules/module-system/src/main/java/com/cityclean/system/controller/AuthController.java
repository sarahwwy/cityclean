package com.cityclean.system.controller;

import com.cityclean.common.api.Result;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.system.service.AuthService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/api/v1/auth/platform/login")
    public Result<Map<String, Object>> platformLogin(@RequestBody PlatformLoginReq req) {
        return Result.ok(authService.platformLogin(req.getUsername(), req.getPassword()));
    }

    @PostMapping("/api/v1/auth/tenant/login")
    public Result<Map<String, Object>> tenantLogin(@RequestBody TenantLoginReq req) {
        return Result.ok(authService.tenantLogin(req.getTenantCode(), req.getUsername(), req.getPassword()));
    }

    @PostMapping("/api/v1/auth/tenant/register")
    public Result<Map<String, Object>> registerTenant(@RequestBody TenantRegisterReq req) {
        return Result.ok(authService.registerTenant(
                req.getTenantCode(), req.getCompanyName(), req.getContactName(),
                req.getContactPhone(), req.getBusinessMode(), req.getPackageCode(),
                req.getAdminUsername(), req.getAdminPassword()));
    }

    @GetMapping("/api/v1/auth/me")
    public Result<Map<String, Object>> me() {
        return Result.ok(authService.buildProfilePayload(SecurityContextHelper.getCurrentUser()));
    }

    @PostMapping("/api/v1/mp/auth/login")
    public Result<Map<String, Object>> mobileLogin(@RequestBody TenantLoginReq req) {
        return Result.ok(authService.tenantLogin(req.getTenantCode(), req.getUsername(), req.getPassword()));
    }

    @PostMapping("/api/v1/mp/auth/wx-login")
    public Result<Map<String, Object>> mobileWxLogin(@RequestBody WxLoginReq req) {
        return Result.ok(authService.mobileWxLogin(req.getTenantCode(), req.getWxCode(), req.getPhone()));
    }

    @Data
    public static class PlatformLoginReq {
        private String username;
        private String password;
    }

    @Data
    public static class TenantLoginReq {
        private String tenantCode;
        private String username;
        private String password;
    }

    @Data
    public static class WxLoginReq {
        private String tenantCode;
        private String wxCode;
        private String phone;
    }

    @Data
    public static class TenantRegisterReq {
        private String tenantCode;
        private String companyName;
        private String contactName;
        private String contactPhone;
        private String businessMode;
        private String packageCode;
        private String adminUsername;
        private String adminPassword;
    }
}
