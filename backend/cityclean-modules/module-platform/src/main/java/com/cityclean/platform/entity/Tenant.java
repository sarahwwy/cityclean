package com.cityclean.platform.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tenant")
public class Tenant extends BaseEntity {
    private String tenantCode;
    private String companyName;
    private String contactName;
    private String contactPhone;
    private String businessMode; // HOME, COMMERCIAL, BOTH
    private Integer geofenceRadiusMeters;
    private String status; // ACTIVE, SUSPENDED, PENDING
}
