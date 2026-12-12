package com.cityclean.job;

import com.cityclean.commercial.service.CommercialService;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Multi-tenant safe daily job: iterates active tenants with COMMERCIAL_CLEANING feature
 * and materializes recurring commercial tasks idempotently 7 days ahead.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommercialPlanTaskJob {

    private final PlatformTenantService platformTenantService;
    private final CommercialService commercialService;

    @Scheduled(cron = "0 5 1 * * ?")
    public void generateUpcomingCommercialTasks() {
        List<Tenant> activeTenants = TenantContextHolder.callIgnoreTenant(platformTenantService::listActiveTenants);
        for (Tenant tenant : activeTenants) {
            if (!platformTenantService.getEnabledFeatures(tenant.getId()).contains(FeatureCode.COMMERCIAL_CLEANING)) {
                continue;
            }
            try {
                Map<String, Object> res = TenantContextHolder.callWithTenant(tenant.getId(), () ->
                        commercialService.generateTasksForRange(null, LocalDate.now(), 7));
                log.info("Generated recurring commercial tasks for tenant {}: {}", tenant.getTenantCode(), res.get("generatedCount"));
            } catch (Exception ex) {
                log.error("Failed generating recurring tasks for tenant {}: {}", tenant.getTenantCode(), ex.getMessage());
            }
        }
    }
}
