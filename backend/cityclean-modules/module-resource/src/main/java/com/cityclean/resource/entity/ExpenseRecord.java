package com.cityclean.resource.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("expense_record")
public class ExpenseRecord extends BaseTenantEntity {
    private Long projectId;
    private String category; // MATERIAL, EQUIPMENT, SUBCONTRACT, OTHER
    private BigDecimal amount;
    private LocalDate expenseDate;
    private String remark;
    private Long operatorUserId;
}
