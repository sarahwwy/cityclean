package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("customer_complaint")
public class CustomerComplaint extends BaseTenantEntity {
    private String complaintNo;
    private Long customerId;
    private String bizType; // HOME_ORDER, COMMERCIAL_PROJECT
    private Long bizId;
    private String severity; // LOW, MEDIUM, HIGH, CRITICAL
    private String title;
    private String description;
    private Long responsibleEmployeeId;
    private Long handlerUserId;
    private Long rectificationTaskId;
    private String status; // OPEN, INVESTIGATING, RESOLVED, CLOSED
    private String resolutionNotes;
    private BigDecimal compensationAmount;
    private Integer customerSatisfied;
    private LocalDateTime resolvedAt;
}
