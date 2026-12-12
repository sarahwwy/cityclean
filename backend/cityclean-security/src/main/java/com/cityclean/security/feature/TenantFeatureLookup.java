package com.cityclean.security.feature;

import java.util.Set;

/**
 * Implemented by module-platform so security layer can dynamically verify tenant subscription & feature entitlements.
 */
public interface TenantFeatureLookup {
    boolean isTenantActive(Long tenantId);
    Set<String> getEnabledFeatures(Long tenantId);
}
