package com.cityclean.security.feature;

/**
 * SPI implemented by platform/app layer to enforce hard employee seat and storage quotas
 * without introducing circular dependencies between core modules and module-platform.
 */
public interface TenantQuotaChecker {
    void checkEmployeeQuota(Long tenantId);
    void checkStorageQuota(Long tenantId, long incomingBytes);
}
