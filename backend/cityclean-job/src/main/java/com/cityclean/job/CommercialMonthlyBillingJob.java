package com.cityclean.job;

import com.cityclean.commercial.service.CommercialBillingService;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Multi-tenant safe monthly billing job: runs on the 1st of every month at 02:30
 * to generate previous month's commercial project bills with true labor + material + expense margins.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommercialMonthlyBillingJob {

    private final PlatformTenantService platformTenantService;
    private final CommercialBillingService billingService;

    @Scheduled(cron = "0 30 2 1 * ?")
    public void generatePreviousMonthBills() {
        String prevMonth = YearMonth.now().minusMonths(1).toString();
        List<Tenant> activeTenants = TenantContextHolder.callIgnoreTenant(platformTenantService::listActiveTenants);
        for (Tenant tenant : activeTenants) {
            if (!platformTenantService.getEnabledFeatures(tenant.getId()).contains(FeatureCode.COMMERCIAL_CLEANING)) {
                continue;
            }
            try {
                Map<String, Object> res = TenantContextHolder.callWithTenant(tenant.getId(), () ->
                        billingService.generateMonthlyBills(prevMonth, null));
                log.info("Monthly billing job for tenant {} ({}): created={}, updated={}",
                        tenant.getTenantCode(), prevMonth, res.get("createdCount"), res.get("updatedCount"));
            } catch (Exception ex) {
                log.error("Monthly billing failed for tenant {}: {}", tenant.getTenantCode(), ex.getMessage());
            }
        }
    }
}
