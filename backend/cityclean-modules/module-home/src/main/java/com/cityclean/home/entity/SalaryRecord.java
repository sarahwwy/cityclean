package com.cityclean.home.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salary_record")
public class SalaryRecord extends BaseTenantEntity {
    private Long employeeId;
    private String bizType; // HOME_ORDER, COMMERCIAL_MONTHLY
    private Long bizId;
    private BigDecimal workHours;
    private BigDecimal baseWage;
    private BigDecimal commissionAmount;
    private BigDecimal totalAmount;
    private String settlementStatus; // PREVIEW, SETTLED
    private String remark;
}
