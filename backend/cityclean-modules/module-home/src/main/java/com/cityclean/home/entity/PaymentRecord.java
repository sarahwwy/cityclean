package com.cityclean.home.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("payment_record")
public class PaymentRecord extends BaseTenantEntity {
    private String bizType; // HOME_ORDER, COMMERCIAL_CONTRACT
    private Long bizId;
    private String recordType; // PAYMENT, REFUND, ADJUSTMENT
    private BigDecimal amount;
    private String paymentMethod;
    private String referenceNo;
    private String remark;
    private Long operatorUserId;
}
