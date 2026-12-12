package com.cityclean.tenant.context;

import java.util.function.Supplier;

public final class TenantContextHolder {
    private static final ThreadLocal<Long> TENANT_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> IGNORE_TENANT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private TenantContextHolder() {}

    public static void setTenantId(Long tenantId) {
        TENANT_ID.set(tenantId);
    }

    public static Long getTenantId() {
        return TENANT_ID.get();
    }

    public static void setIgnoreTenant(boolean ignore) {
        IGNORE_TENANT.set(ignore);
    }

    public static boolean isIgnoreTenant() {
        return Boolean.TRUE.equals(IGNORE_TENANT.get());
    }

    public static void clear() {
        TENANT_ID.remove();
        IGNORE_TENANT.remove();
    }

    public static <T> T callWithTenant(Long tenantId, Supplier<T> action) {
        Long prevTenant = TENANT_ID.get();
        Boolean prevIgnore = IGNORE_TENANT.get();
        try {
            TENANT_ID.set(tenantId);
            IGNORE_TENANT.set(Boolean.FALSE);
            return action.get();
        } finally {
            restore(prevTenant, prevIgnore);
        }
    }

    public static void runWithTenant(Long tenantId, Runnable action) {
        callWithTenant(tenantId, () -> {
            action.run();
            return null;
        });
    }

    public static <T> T callIgnoreTenant(Supplier<T> action) {
        Long prevTenant = TENANT_ID.get();
        Boolean prevIgnore = IGNORE_TENANT.get();
        try {
            IGNORE_TENANT.set(Boolean.TRUE);
            return action.get();
        } finally {
            restore(prevTenant, prevIgnore);
        }
    }

    private static void restore(Long prevTenant, Boolean prevIgnore) {
        if (prevTenant == null) {
            TENANT_ID.remove();
        } else {
            TENANT_ID.set(prevTenant);
        }
        if (prevIgnore == null) {
            IGNORE_TENANT.remove();
        } else {
            IGNORE_TENANT.set(prevIgnore);
        }
    }
}
