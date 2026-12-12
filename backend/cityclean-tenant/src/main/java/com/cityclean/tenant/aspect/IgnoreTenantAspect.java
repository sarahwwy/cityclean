package com.cityclean.tenant.aspect;

import com.cityclean.tenant.context.TenantContextHolder;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class IgnoreTenantAspect {

    @Around("@annotation(com.cityclean.tenant.annotation.IgnoreTenant) || @within(com.cityclean.tenant.annotation.IgnoreTenant)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        boolean previous = TenantContextHolder.isIgnoreTenant();
        try {
            TenantContextHolder.setIgnoreTenant(true);
            return joinPoint.proceed();
        } finally {
            TenantContextHolder.setIgnoreTenant(previous);
        }
    }
}
