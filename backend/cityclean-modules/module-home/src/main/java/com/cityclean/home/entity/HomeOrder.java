package com.cityclean.home.entity;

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
@TableName("home_order")
public class HomeOrder extends BaseTenantEntity {
    private String orderNo;
    private Long customerId;
    private Long locationId;
    private Long serviceId;
    private LocalDate scheduledDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private BigDecimal areaSqm;
    private Integer requiredStaff;
    private String specialRequirements;
    private BigDecimal quotedAmount;
    private BigDecimal discountAmount;
    private BigDecimal payableAmount;
    private BigDecimal paidAmount;
    private BigDecimal refundedAmount;
    private String orderStatus;
    private Long deptId;
    private Long teamId;
    private Long createdByUserId;
    private Integer customerRating;
    private String customerFeedback;
    @Version
    private Integer version;
}
