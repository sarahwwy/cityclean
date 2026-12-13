package com.cityclean.resource.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("inventory_item")
public class InventoryItem extends BaseTenantEntity {
    private String itemCode;
    private String itemName;
    private String category; // CLEANER, DISINFECTANT, CONSUMABLE, TOOL
    private String unit;
    private BigDecimal unitCost;
    private BigDecimal currentStock;
    private BigDecimal minStock;
    private String storageLocation;
    private String status;
}
