package com.cityclean.platform.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tenant_subscription")
public class TenantSubscription extends BaseEntity {
    private Long tenantId;
    private Long packageId;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer extraEmployees;
    private Integer extraStorageMb;
    private String status;
}
