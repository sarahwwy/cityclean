package com.cityclean.home.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("home_order_item")
public class HomeOrderItem extends BaseTenantEntity {
    private Long orderId;
    private String itemName;
    private String pricingMode;
    private BigDecimal unitPrice;
    private BigDecimal quantity;
    private BigDecimal subtotalAmount;
    private Integer isAddon;
}
