package com.cityclean.home.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cleaning_service")
public class CleaningService extends BaseTenantEntity {
    private String serviceCode;
    private String serviceName;
    private String pricingMode; // FIXED, HOURLY, PER_SQM
    private BigDecimal basePrice;
    private BigDecimal estimatedHours;
    private Integer requiredStaff;
    private String defaultChecklistJson;
    private String description;
    private Integer bookable;
    private String status;
}
