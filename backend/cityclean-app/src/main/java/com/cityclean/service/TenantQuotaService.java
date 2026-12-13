package com.cityclean.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.infra.file.FileRecord;
import com.cityclean.infra.file.FileRecordMapper;
import com.cityclean.infra.notification.NotificationService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.security.feature.TenantQuotaChecker;
import com.cityclean.tenant.context.TenantContextHolder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Enforces hard tenant quotas (employee seats & storage MB), exports custom Micrometer metrics,
 * and aggregates real-time SaaS platform health & alert snapshots.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantQuotaService implements TenantQuotaChecker {

    private final PlatformTenantService platformTenantService;
    private final EmployeeMapper employeeMapper;
    private final FileRecordMapper fileRecordMapper;
    private final NotificationService notificationService;
    private final MeterRegistry meterRegistry;
    private final DataSource dataSource;
    private final StringRedisTemplate redisTemplate;
    private final ConnectionFactory rabbitConnectionFactory;

    private Counter employeeQuotaRejections;
    private Counter storageQuotaRejections;

    @PostConstruct
    public void initMetrics() {
        employeeQuotaRejections = Counter.builder("cityclean_quota_rejections_total")
                .tag("type", "employee")
                .description("Total requests rejected due to tenant employee seat quota")
                .register(meterRegistry);
        storageQuotaRejections = Counter.builder("cityclean_quota_rejections_total")
                .tag("type", "storage")
                .description("Total file uploads rejected due to tenant storage quota")
                .register(meterRegistry);
        Gauge.builder("cityclean_tenants_active", this, s -> {
            try {
                return TenantContextHolder.callIgnoreTenant(() -> platformTenantService.listActiveTenants().size());
            } catch (Exception e) {
                return 0;
            }
        }).description("Number of active SaaS tenants").register(meterRegistry);
    }

    @Override
    public void checkEmployeeQuota(Long tenantId) {
        if (tenantId == null || tenantId <= 0) return;
        PlatformTenantService.QuotaLimits limits = platformTenantService.getEffectiveQuota(tenantId);
        if ("NONE".equals(limits.packageCode())) return;

        long current = countActiveEmployees(tenantId);
        if (current >= limits.maxEmployees()) {
            employeeQuotaRejections.increment();
            notificationService.sendToTenantAdmins(
                    "SYSTEM",
                    "员工席位配额已满（硬拦截）",
                    String.format("当前企业员工人数已达套餐上限（%d / %d 人），新增员工已被拦截。请联系平台升级套餐或购买增额席位。",
                            current, limits.maxEmployees()),
                    "QUOTA",
                    tenantId);
            throw new BizException(ErrorCode.QUOTA_EXCEEDED,
                    String.format("当前套餐员工席位已满（%d/%d 人），请升级套餐或增购员工席位", current, limits.maxEmployees()));
        }
    }

    @Override
    public void checkStorageQuota(Long tenantId, long incomingBytes) {
        if (tenantId == null || tenantId <= 0) return;
        PlatformTenantService.QuotaLimits limits = platformTenantService.getEffectiveQuota(tenantId);
        if ("NONE".equals(limits.packageCode())) return;

        long usedBytes = sumStorageBytes(tenantId);
        long limitBytes = (long) Math.max(0, limits.maxStorageMb()) * 1024L * 1024L;
        if (usedBytes + incomingBytes > limitBytes) {
            storageQuotaRejections.increment();
            double usedMb = Math.round(usedBytes / (1024.0 * 1024.0) * 100.0) / 100.0;
            notificationService.sendToTenantAdmins(
                    "SYSTEM",
                    "存储空间配额已满（硬拦截）",
                    String.format("企业文件存储已使用 %.2f MB / %d MB，本次上传已被拦截。请联系平台扩容存储空间。",
                            usedMb, limits.maxStorageMb()),
                    "QUOTA",
                    tenantId);
            throw new BizException(ErrorCode.QUOTA_EXCEEDED,
                    String.format("企业存储空间配额不足（已用 %.2f MB / 上限 %d MB），请升级套餐或扩容存储",
                            usedMb, limits.maxStorageMb()));
        }
    }

    public long countActiveEmployees(Long tenantId) {
        return TenantContextHolder.callWithTenant(tenantId, () ->
                employeeMapper.selectCount(new LambdaQueryWrapper<Employee>()
                        .ne(Employee::getEmploymentStatus, "RESIGNED")));
    }

    public long sumStorageBytes(Long tenantId) {
        return TenantContextHolder.callWithTenant(tenantId, () -> {
            List<FileRecord> files = fileRecordMapper.selectList(null);
            return files.stream().mapToLong(f -> f.getFileSize() != null ? f.getFileSize() : 0L).sum();
        });
    }

    public Map<String, Object> getTenantUsageSummary(Long tenantId) {
        PlatformTenantService.QuotaLimits limits = platformTenantService.getEffectiveQuota(tenantId);
        long empCount = countActiveEmployees(tenantId);
        long storageBytes = sumStorageBytes(tenantId);
        double storageMb = Math.round(storageBytes / (1024.0 * 1024.0) * 100.0) / 100.0;

        int empPct = limits.maxEmployees() > 0
                ? (int) Math.min(100, Math.round(empCount * 100.0 / limits.maxEmployees())) : 0;
        int storagePct = limits.maxStorageMb() > 0
                ? (int) Math.min(100, Math.round(storageMb * 100.0 / limits.maxStorageMb())) : 0;

        long daysRemaining = limits.endDate() != null
                ? ChronoUnit.DAYS.between(LocalDate.now(), limits.endDate()) : 0;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tenantId", tenantId);
        out.put("packageCode", limits.packageCode());
        out.put("packageName", limits.packageName());
        out.put("subscriptionEndDate", limits.endDate());
        out.put("daysRemaining", daysRemaining);
        out.put("employeeCount", empCount);
        out.put("employeeLimit", limits.maxEmployees());
        out.put("extraEmployees", limits.extraEmployees());
        out.put("employeeUsagePct", empPct);
        out.put("storageUsedBytes", storageBytes);
        out.put("storageUsedMb", storageMb);
        out.put("storageLimitMb", limits.maxStorageMb());
        out.put("extraStorageMb", limits.extraStorageMb());
        out.put("storageUsagePct", storagePct);
        out.put("enabledFeatures", platformTenantService.getEnabledFeatures(tenantId));
        return out;
    }

    public List<Map<String, Object>> listAllTenantsWithLiveUsage() {
        List<Map<String, Object>> tenants = platformTenantService.listTenantsWithSubscription();
        for (Map<String, Object> row : tenants) {
            Long tid = (Long) row.get("id");
            long empCount = countActiveEmployees(tid);
            long storageBytes = sumStorageBytes(tid);
            double storageMb = Math.round(storageBytes / (1024.0 * 1024.0) * 100.0) / 100.0;
            int maxEmp = row.get("maxEmployees") instanceof Number n ? n.intValue() : 0;
            int maxStorage = row.get("maxStorageMb") instanceof Number n ? n.intValue() : 0;
            int empPct = maxEmp > 0 ? (int) Math.min(100, Math.round(empCount * 100.0 / maxEmp)) : 0;
            int storagePct = maxStorage > 0 ? (int) Math.min(100, Math.round(storageMb * 100.0 / maxStorage)) : 0;

            row.put("employeeCount", empCount);
            row.put("employeeUsagePct", empPct);
            row.put("storageUsedMb", storageMb);
            row.put("storageUsagePct", storagePct);
            row.put("quotaAlert", empPct >= 80 || storagePct >= 80);
        }
        return tenants;
    }

    public Map<String, Object> getPlatformMonitoringSnapshot() {
        Runtime rt = Runtime.getRuntime();
        long heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long heapMaxMb = rt.maxMemory() / (1024 * 1024);
        long uptimeSec = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;

        boolean mysqlUp = checkMysql();
        boolean redisUp = checkRedis();
        boolean rabbitUp = checkRabbit();

        List<Map<String, Object>> tenantUsages = listAllTenantsWithLiveUsage();
        List<Map<String, Object>> activeAlerts = new ArrayList<>();
        if (!mysqlUp) activeAlerts.add(Map.of("level", "CRITICAL", "source", "MySQL", "message", "数据库连接异常"));
        if (!redisUp) activeAlerts.add(Map.of("level", "WARNING", "source", "Redis", "message", "Redis 缓存连接异常"));
        if (!rabbitUp) activeAlerts.add(Map.of("level", "WARNING", "source", "RabbitMQ", "message", "RabbitMQ 消息队列不可用（已启用本地兜底）"));

        for (Map<String, Object> t : tenantUsages) {
            if (Boolean.TRUE.equals(t.get("quotaAlert"))) {
                activeAlerts.add(Map.of(
                        "level", "WARNING",
                        "source", "Quota",
                        "message", String.format("租户「%s」配额使用率接近上限（员工 %s/%s，存储 %s/%s MB）",
                                t.get("companyName"), t.get("employeeCount"), t.get("maxEmployees"),
                                t.get("storageUsedMb"), t.get("maxStorageMb"))
                ));
            }
            Object endObj = t.get("subscriptionEndDate");
            if (endObj instanceof LocalDate endDate && ChronoUnit.DAYS.between(LocalDate.now(), endDate) <= 30) {
                activeAlerts.add(Map.of(
                        "level", "INFO",
                        "source", "Subscription",
                        "message", String.format("租户「%s」订阅将于 %s 到期，请提醒续费", t.get("companyName"), endDate)
                ));
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", (mysqlUp && redisUp && rabbitUp) ? "HEALTHY" : "DEGRADED");
        out.put("uptimeSeconds", uptimeSec);
        out.put("jvmHeapUsedMb", heapUsedMb);
        out.put("jvmHeapMaxMb", heapMaxMb);
        out.put("cpuCores", rt.availableProcessors());
        out.put("services", Map.of(
                "mysql", mysqlUp ? "UP" : "DOWN",
                "redis", redisUp ? "UP" : "DOWN",
                "rabbitmq", rabbitUp ? "UP" : "DOWN"
        ));
        out.put("metrics", Map.of(
                "employeeQuotaRejections", employeeQuotaRejections != null ? (long) employeeQuotaRejections.count() : 0L,
                "storageQuotaRejections", storageQuotaRejections != null ? (long) storageQuotaRejections.count() : 0L,
                "prometheusEndpoint", "/actuator/prometheus"
        ));
        out.put("activeAlerts", activeAlerts);
        return out;
    }

    private boolean checkMysql() {
        try (Connection c = dataSource.getConnection()) {
            return c.isValid(2);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean checkRedis() {
        try {
            String pong = redisTemplate.getConnectionFactory().getConnection().ping();
            return "PONG".equalsIgnoreCase(pong);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean checkRabbit() {
        try (var conn = rabbitConnectionFactory.createConnection()) {
            return conn.isOpen();
        } catch (Exception e) {
            return false;
        }
    }
}
