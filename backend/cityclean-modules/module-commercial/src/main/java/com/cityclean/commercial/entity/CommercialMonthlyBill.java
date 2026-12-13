package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("commercial_monthly_bill")
public class CommercialMonthlyBill extends BaseTenantEntity {
    private String billNo;
    private Long projectId;
    private Long contractId;
    private Long customerId;
    private String billMonth; // YYYY-MM
    private BigDecimal contractRevenue;
    private BigDecimal laborCost;
    private BigDecimal materialCost;
    private BigDecimal otherExpense;
    private BigDecimal grossProfit;
    private BigDecimal grossMarginPct;
    private BigDecimal totalWorkHours;
    private BigDecimal taskCompletionRate;
    private BigDecimal avgQualityScore;
    private BigDecimal paidAmount;
    private String billStatus; // DRAFT, ISSUED, PARTIAL_PAID, PAID
    private LocalDateTime issuedAt;
}
