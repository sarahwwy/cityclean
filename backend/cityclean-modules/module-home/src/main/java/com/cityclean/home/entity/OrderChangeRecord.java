package com.cityclean.home.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("order_change_record")
public class OrderChangeRecord extends BaseTenantEntity {
    private Long orderId;
    private String changeType; // RESCHEDULE, ADDON, CANCEL, REFUND, EXCEPTION
    private String detail;
    private BigDecimal amountDelta;
    private Long operatorUserId;
}
