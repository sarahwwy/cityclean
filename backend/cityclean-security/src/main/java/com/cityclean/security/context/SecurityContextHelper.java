package com.cityclean.security.context;

import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.enums.UserType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.security.model.LoginUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityContextHelper {
    private SecurityContextHelper() {}

    public static LoginUser getCurrentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;
    }

    public static LoginUser getCurrentUser() {
        LoginUser user = getCurrentUserOrNull();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public static Long getUserId() {
        LoginUser user = getCurrentUserOrNull();
        return user != null ? user.getUserId() : 0L;
    }

    public static Long getTenantId() {
        LoginUser user = getCurrentUserOrNull();
        if (user != null && user.getTenantId() != null) {
            return user.getTenantId();
        }
        Long ctxTenant = com.cityclean.tenant.context.TenantContextHolder.getTenantId();
        if (ctxTenant != null) {
            return ctxTenant;
        }
        throw new BizException(ErrorCode.UNAUTHORIZED);
    }

    public static Long getEmployeeId() {
        return getCurrentUser().getEmployeeId();
    }

    public static DataScopeType getDataScope() {
        DataScopeType scope = getCurrentUser().getDataScope();
        return scope != null ? scope : DataScopeType.SELF;
    }

    public static boolean isPlatformAdmin() {
        LoginUser user = getCurrentUserOrNull();
        return user != null && user.getUserType() == UserType.PLATFORM_ADMIN;
    }
}
