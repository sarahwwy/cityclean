package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("service_contract")
public class ServiceContract extends BaseTenantEntity {
    private String contractNo;
    private Long customerId;
    private String contractName;
    private BigDecimal totalAmount;
    private BigDecimal monthlyAmount;
    private String billingCycle; // MONTHLY, QUARTERLY
    private LocalDate startDate;
    private LocalDate endDate;
    private String serviceStandard;
    private Integer headcount;
    private String status; // DRAFT, ACTIVE, EXPIRED, TERMINATED
}
