package com.cityclean.controller;

import com.cityclean.common.api.Result;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.service.TenantQuotaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class SaaSCommercialController {

    private final TenantQuotaService quotaService;

    @GetMapping("/api/v1/tenant/subscription/usage")
    public Result<Map<String, Object>> myUsage() {
        return Result.ok(quotaService.getTenantUsageSummary(SecurityContextHelper.getTenantId()));
    }

    @GetMapping("/api/v1/platform/tenants/usage")
    public Result<List<Map<String, Object>>> allTenantsUsage() {
        return Result.ok(quotaService.listAllTenantsWithLiveUsage());
    }

    @GetMapping("/api/v1/platform/monitoring")
    public Result<Map<String, Object>> platformMonitoring() {
        return Result.ok(quotaService.getPlatformMonitoringSnapshot());
    }
}
