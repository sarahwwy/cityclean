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
            int baseEmp = pkg != null && pkg.getMaxEmployees() != null ? pkg.getMaxEmployees() : 0;
            int baseStorage = pkg != null && pkg.getMaxStorageMb() != null ? pkg.getMaxStorageMb() : 0;
            int extraEmp = sub != null && sub.getExtraEmployees() != null ? sub.getExtraEmployees() : 0;
            int extraStorage = sub != null && sub.getExtraStorageMb() != null ? sub.getExtraStorageMb() : 0;
            row.put("packageCode", pkg != null ? pkg.getPackageCode() : null);
            row.put("packageName", pkg != null ? pkg.getPackageName() : null);
            row.put("maxEmployees", Math.max(0, baseEmp + extraEmp));
            row.put("extraEmployees", extraEmp);
            row.put("maxStorageMb", Math.max(0, baseStorage + extraStorage));
            row.put("extraStorageMb", extraStorage);
            row.put("subscriptionEndDate", sub != null ? sub.getEndDate() : null);
            result.add(row);
        }
        return result;
    }

    public QuotaLimits getEffectiveQuota(Long tenantId) {
        TenantSubscription sub = getActiveSubscription(tenantId);
        if (sub == null) {
            return new QuotaLimits("NONE", "未订阅", 0, 0, 0, 0, null);
        }
        TenantPackage pkg = packageMapper.selectById(sub.getPackageId());
        int baseEmp = pkg != null && pkg.getMaxEmployees() != null ? pkg.getMaxEmployees() : 20;
        int baseStorage = pkg != null && pkg.getMaxStorageMb() != null ? pkg.getMaxStorageMb() : 2048;
        int extraEmp = sub.getExtraEmployees() != null ? sub.getExtraEmployees() : 0;
        int extraStorage = sub.getExtraStorageMb() != null ? sub.getExtraStorageMb() : 0;
        return new QuotaLimits(
                pkg != null ? pkg.getPackageCode() : "BASIC",
                pkg != null ? pkg.getPackageName() : "基础版",
                Math.max(0, baseEmp + extraEmp),
                Math.max(0, baseStorage + extraStorage),
                extraEmp,
                extraStorage,
                sub.getEndDate()
        );
    }

    public record QuotaLimits(
            String packageCode,
            String packageName,
            int maxEmployees,
            int maxStorageMb,
            int extraEmployees,
            int extraStorageMb,
            LocalDate endDate
    ) {}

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
        sub.setExtraEmployees(0);
        sub.setExtraStorageMb(0);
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
        int carryExtraEmp = current != null && current.getExtraEmployees() != null ? current.getExtraEmployees() : 0;
        int carryExtraStorage = current != null && current.getExtraStorageMb() != null ? current.getExtraStorageMb() : 0;
        if (current != null) {
            current.setStatus("CANCELLED");
            subscriptionMapper.updateById(current);
        }
        TenantSubscription sub = new TenantSubscription();
        sub.setTenantId(tenantId);
        sub.setPackageId(pkg.getId());
        sub.setStartDate(LocalDate.now());
        sub.setEndDate(LocalDate.now().plusMonths(Math.max(1, extendMonths)));
        sub.setExtraEmployees(carryExtraEmp);
        sub.setExtraStorageMb(carryExtraStorage);
        sub.setStatus("ACTIVE");
        subscriptionMapper.insert(sub);

        if ("PRO".equals(pkg.getPackageCode()) || "ENTERPRISE".equals(pkg.getPackageCode())) {
            t.setBusinessMode("BOTH");
            tenantMapper.updateById(t);
        }
        auditLogService.record("PLATFORM", "CHANGE_PACKAGE", "TENANT", tenantId,
                "切换套餐为 " + pkg.getPackageName() + "，有效期 " + extendMonths + " 个月");
    }

    @Transactional
    public void updateQuotaAddon(Long tenantId, Integer extraEmployees, Integer extraStorageMb) {
        getById(tenantId);
        TenantSubscription sub = getActiveSubscription(tenantId);
        if (sub == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "该租户当前无有效订阅记录");
        }
        if (extraEmployees != null) sub.setExtraEmployees(extraEmployees);
        if (extraStorageMb != null) sub.setExtraStorageMb(extraStorageMb);
        subscriptionMapper.updateById(sub);
        auditLogService.record("PLATFORM", "UPDATE_QUOTA_ADDON", "TENANT", tenantId,
                "调整配额增额：员工席位 " + sub.getExtraEmployees() + "，存储空间 " + sub.getExtraStorageMb() + " MB");
    }
}
