package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * Maps onto the shared append-only payment_record ledger without coupling module-commercial to module-home.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("payment_record")
public class CommercialBillPayment extends BaseTenantEntity {
    private String bizType; // COMMERCIAL_BILL
    private Long bizId;
    private String recordType; // PAYMENT
    private BigDecimal amount;
    private String paymentMethod;
    private String referenceNo;
    private String remark;
    private Long operatorUserId;
}
