package com.cityclean.resource.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("equipment")
public class Equipment extends BaseTenantEntity {
    private String assetCode;
    private String equipmentName;
    private String model;
    private LocalDate purchaseDate;
    private BigDecimal purchaseCost;
    private Long currentHolderEmployeeId;
    private Long currentProjectId;
    private String status; // AVAILABLE, IN_USE, MAINTENANCE, RETIRED
    private LocalDate lastMaintenanceDate;
    private LocalDate nextMaintenanceDate;
}
