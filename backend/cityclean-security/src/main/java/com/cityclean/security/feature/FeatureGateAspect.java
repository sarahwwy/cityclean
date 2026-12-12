package com.cityclean.security.feature;

import com.cityclean.common.enums.UserType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Set;

@Aspect
@Component
@RequiredArgsConstructor
public class FeatureGateAspect {

    private final ObjectProvider<TenantFeatureLookup> featureLookupProvider;

    @Before("@annotation(com.cityclean.security.feature.RequireFeature) || @within(com.cityclean.security.feature.RequireFeature)")
    public void checkFeature(JoinPoint joinPoint) {
        LoginUser user = SecurityContextHelper.getCurrentUser();
        if (user.getUserType() == UserType.PLATFORM_ADMIN) {
            return;
        }
        RequireFeature annotation = resolveAnnotation(joinPoint);
        if (annotation == null) {
            return;
        }
        String requiredFeature = annotation.value();
        TenantFeatureLookup lookup = featureLookupProvider.getIfAvailable();
        if (lookup != null) {
            if (!lookup.isTenantActive(user.getTenantId())) {
                throw new BizException(ErrorCode.TENANT_DISABLED);
            }
            Set<String> liveFeatures = lookup.getEnabledFeatures(user.getTenantId());
            if (!liveFeatures.contains(requiredFeature)) {
                throw new BizException(ErrorCode.FEATURE_NOT_ENABLED,
                        "当前企业套餐未开通「" + requiredFeature + "」功能，请升级套餐后使用");
            }
        } else if (user.getFeatures() == null || !user.getFeatures().contains(requiredFeature)) {
            throw new BizException(ErrorCode.FEATURE_NOT_ENABLED);
        }
    }

    private RequireFeature resolveAnnotation(JoinPoint joinPoint) {
        MethodSignature sig = (MethodSignature) joinPoint.getSignature();
        Method method = sig.getMethod();
        RequireFeature onMethod = method.getAnnotation(RequireFeature.class);
        if (onMethod != null) {
            return onMethod;
        }
        return joinPoint.getTarget().getClass().getAnnotation(RequireFeature.class);
    }
}
