package com.cityclean.platform.controller;

import com.cityclean.common.api.Result;
import com.cityclean.platform.entity.TenantPackage;
import com.cityclean.platform.service.PlatformTenantService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/platform")
@RequiredArgsConstructor
public class PlatformController {

    private final PlatformTenantService platformTenantService;

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        List<Map<String, Object>> tenants = platformTenantService.listTenantsWithSubscription();
        long activeCount = tenants.stream().filter(t -> "ACTIVE".equals(t.get("status"))).count();
        return Result.ok(Map.of(
                "totalTenants", tenants.size(),
                "activeTenants", activeCount,
                "packages", platformTenantService.listPackages()
        ));
    }

    @GetMapping("/tenants")
    public Result<List<Map<String, Object>>> listTenants() {
        return Result.ok(platformTenantService.listTenantsWithSubscription());
    }

    @GetMapping("/packages")
    public Result<List<TenantPackage>> listPackages() {
        return Result.ok(platformTenantService.listPackages());
    }

    @PatchMapping("/tenants/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody StatusReq req) {
        platformTenantService.updateTenantStatus(id, req.getStatus());
        return Result.ok();
    }

    @PostMapping("/tenants/{id}/subscription")
    public Result<Void> changePackage(@PathVariable Long id, @RequestBody PackageChangeReq req) {
        platformTenantService.changePackage(id, req.getPackageCode(), req.getMonths() != null ? req.getMonths() : 12);
        return Result.ok();
    }

    @PostMapping("/tenants/{id}/quota-addon")
    public Result<Void> updateQuotaAddon(@PathVariable Long id, @RequestBody QuotaAddonReq req) {
        platformTenantService.updateQuotaAddon(id, req.getExtraEmployees(), req.getExtraStorageMb());
        return Result.ok();
    }

    @Data
    public static class StatusReq {
        private String status;
    }

    @Data
    public static class PackageChangeReq {
        private String packageCode;
        private Integer months;
    }

    @Data
    public static class QuotaAddonReq {
        private Integer extraEmployees;
        private Integer extraStorageMb;
    }
}
