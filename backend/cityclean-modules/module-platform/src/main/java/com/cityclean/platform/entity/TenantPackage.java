package com.cityclean.platform.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tenant_package")
public class TenantPackage extends BaseEntity {
    private String packageCode;
    private String packageName;
    private BigDecimal monthlyPrice;
    private Integer maxEmployees;
    private Integer maxStorageMb;
    private String featuresJson;
    private String description;
    private String status;
}
