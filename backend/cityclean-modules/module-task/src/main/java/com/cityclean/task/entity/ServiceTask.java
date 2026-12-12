package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("service_task")
public class ServiceTask extends BaseTenantEntity {
    private String taskNo;
    private String sourceType; // HOME_ORDER, COMMERCIAL_PLAN, QUALITY_RECTIFICATION, EQUIPMENT_MAINTENANCE
    private Long sourceId;
    private String title;
    private Long customerId;
    private Long projectId;
    private Long siteId;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private Integer geofenceRadiusMeters;
    private LocalDate scheduledDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private String planSlotKey;
    private String taskStatus;
    private Long deptId;
    private Long teamId;
    private Long supervisorEmployeeId;
    private String completionNotes;
    @Version
    private Integer version;
}
