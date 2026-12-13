package com.cityclean.resource.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("equipment_log")
public class EquipmentLog extends BaseTenantEntity {
    private Long equipmentId;
    private String actionType; // CHECKOUT, RETURN, REPAIR_REPORT, MAINTENANCE_DONE
    private Long employeeId;
    private Long projectId;
    private Long maintenanceTaskId;
    private BigDecimal costAmount;
    private String notes;
    private Long operatorUserId;
}
