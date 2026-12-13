package com.cityclean.resource.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("stock_transaction")
public class StockTransaction extends BaseTenantEntity {
    private Long itemId;
    private String txType; // IN, OUT, ADJUST
    private BigDecimal quantity;
    private BigDecimal unitCost;
    private BigDecimal totalCost;
    private Long projectId;
    private Long employeeId;
    private String referenceNo;
    private String remark;
    private Long operatorUserId;
}
