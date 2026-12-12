package com.cityclean.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.entity.TenantPackage;
import com.cityclean.platform.entity.TenantSubscription;
import com.cityclean.platform.mapper.TenantMapper;
import com.cityclean.platform.mapper.TenantPackageMapper;
import com.cityclean.platform.mapper.TenantSubscriptionMapper;
import com.cityclean.security.feature.TenantFeatureLookup;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PlatformTenantService implements TenantFeatureLookup {

    private final TenantMapper tenantMapper;
    private final TenantPackageMapper packageMapper;
    private final TenantSubscriptionMapper subscriptionMapper;
    private final ObjectMapper objectMapper;
    private final AuditLogService auditLogService;

    public Tenant findByCode(String tenantCode) {
        return tenantMapper.selectOne(new LambdaQueryWrapper<Tenant>()
                .eq(Tenant::getTenantCode, tenantCode));
    }

    public Tenant getById(Long tenantId) {
        Tenant t = tenantMapper.selectById(tenantId);
        if (t == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "租户不存在");
        }
        return t;
    }

    @Override
    public boolean isTenantActive(Long tenantId) {
        if (tenantId == null) return false;
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null || !"ACTIVE".equals(tenant.getStatus())) {
            return false;
        }
        TenantSubscription sub = getActiveSubscription(tenantId);
        return sub != null && !sub.getEndDate().isBefore(LocalDate.now());
    }

    @Override
    public Set<String> getEnabledFeatures(Long tenantId) {
        TenantSubscription sub = getActiveSubscription(tenantId);
        if (sub == null) {
            return Set.of();
        }
        TenantPackage pkg = packageMapper.selectById(sub.getPackageId());
        if (pkg == null || pkg.getFeaturesJson() == null) {
            return Set.of();
        }
        try {
            List<String> list = objectMapper.readValue(pkg.getFeaturesJson(), new TypeReference<>() {});
            return new LinkedHashSet<>(list);
        } catch (Exception e) {
            return Set.of();
        }
    }

    public TenantSubscription getActiveSubscription(Long tenantId) {
        return subscriptionMapper.selectOne(new LambdaQueryWrapper<TenantSubscription>()
                .eq(TenantSubscription::getTenantId, tenantId)
                .eq(TenantSubscription::getStatus, "ACTIVE")
                .orderByDesc(TenantSubscription::getEndDate)
                .last("LIMIT 1"));
    }

    public TenantPackage getPackageByCode(String packageCode) {
        TenantPackage pkg = packageMapper.selectOne(new LambdaQueryWrapper<TenantPackage>()
                .eq(TenantPackage::getPackageCode, packageCode));
        if (pkg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "套餐不存在: " + packageCode);
        }
        return pkg;
    }

    public List<TenantPackage> listPackages() {
        return packageMapper.selectList(new LambdaQueryWrapper<TenantPackage>().orderByAsc(TenantPackage::getMonthlyPrice));
    }

    public List<Map<String, Object>> listTenantsWithSubscription() {
        List<Tenant> tenants = tenantMapper.selectList(new LambdaQueryWrapper<Tenant>().orderByDesc(Tenant::getId));
        Map<Long, TenantPackage> pkgMap = new HashMap<>();
        listPackages().forEach(p -> pkgMap.put(p.getId(), p));

        List<Map<String, Object>> result = new ArrayList<>();
        for (Tenant t : tenants) {
            TenantSubscription sub = getActiveSubscription(t.getId());
            TenantPackage pkg = sub != null ? pkgMap.get(sub.getPackageId()) : null;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", t.getId());
            row.put("tenantCode", t.getTenantCode());
            row.put("companyName", t.getCompanyName());
            row.put("contactName", t.getContactName());
            row.put("contactPhone", t.getContactPhone());
            row.put("businessMode", t.getBusinessMode());
            row.put("geofenceRadiusMeters", t.getGeofenceRadiusMeters());
            row.put("status", t.getStatus());
            row.put("createdAt", t.getCreatedAt());
            row.put("packageCode", pkg != null ? pkg.getPackageCode() : null);
            row.put("packageName", pkg != null ? pkg.getPackageName() : null);
            row.put("maxEmployees", pkg != null ? pkg.getMaxEmployees() : 0);
            row.put("subscriptionEndDate", sub != null ? sub.getEndDate() : null);
            result.add(row);
        }
        return result;
    }

    public List<Tenant> listActiveTenants() {
        return tenantMapper.selectList(new LambdaQueryWrapper<Tenant>().eq(Tenant::getStatus, "ACTIVE"));
    }

    @Transactional
    public Tenant createTenantWithSubscription(String tenantCode,
                                               String companyName,
                                               String contactName,
                                               String contactPhone,
                                               String businessMode,
                                               String packageCode,
                                               int durationMonths) {
        if (findByCode(tenantCode) != null) {
            throw new BizException(ErrorCode.CONFLICT, "企业编码已存在: " + tenantCode);
        }
        TenantPackage pkg = getPackageByCode(packageCode != null ? packageCode : "BASIC");

        Tenant tenant = new Tenant();
        tenant.setTenantCode(tenantCode.trim().toLowerCase());
        tenant.setCompanyName(companyName);
        tenant.setContactName(contactName);
        tenant.setContactPhone(contactPhone);
        tenant.setBusinessMode(businessMode != null ? businessMode : "HOME");
        tenant.setGeofenceRadiusMeters(200);
        tenant.setStatus("ACTIVE");
        tenantMapper.insert(tenant);

        TenantSubscription sub = new TenantSubscription();
        sub.setTenantId(tenant.getId());
        sub.setPackageId(pkg.getId());
        sub.setStartDate(LocalDate.now());
        sub.setEndDate(LocalDate.now().plusMonths(Math.max(1, durationMonths)));
        sub.setStatus("ACTIVE");
        subscriptionMapper.insert(sub);

        auditLogService.record("PLATFORM", "CREATE_TENANT", "TENANT", tenant.getId(),
                "创建租户 " + companyName + " (" + tenantCode + "), 套餐: " + pkg.getPackageName());
        return tenant;
    }

    @Transactional
    public void updateTenantStatus(Long tenantId, String status) {
        Tenant t = getById(tenantId);
        t.setStatus(status);
        tenantMapper.updateById(t);
        auditLogService.record("PLATFORM", "UPDATE_TENANT_STATUS", "TENANT", tenantId, "状态更新为 " + status);
    }

    @Transactional
    public void changePackage(Long tenantId, String packageCode, int extendMonths) {
        Tenant t = getById(tenantId);
        TenantPackage pkg = getPackageByCode(packageCode);
        TenantSubscription current = getActiveSubscription(tenantId);
        if (current != null) {
            current.setStatus("CANCELLED");
            subscriptionMapper.updateById(current);
        }
        TenantSubscription sub = new TenantSubscription();
        sub.setTenantId(tenantId);
        sub.setPackageId(pkg.getId());
        sub.setStartDate(LocalDate.now());
        sub.setEndDate(LocalDate.now().plusMonths(Math.max(1, extendMonths)));
        sub.setStatus("ACTIVE");
        subscriptionMapper.insert(sub);

        // Sync business mode when upgrading to commercial-capable package
        if ("PRO".equals(pkg.getPackageCode()) || "ENTERPRISE".equals(pkg.getPackageCode())) {
            t.setBusinessMode("BOTH");
            tenantMapper.updateById(t);
        }
        auditLogService.record("PLATFORM", "CHANGE_PACKAGE", "TENANT", tenantId,
                "切换套餐为 " + pkg.getPackageName() + "，有效期 " + extendMonths + " 个月");
    }
}
