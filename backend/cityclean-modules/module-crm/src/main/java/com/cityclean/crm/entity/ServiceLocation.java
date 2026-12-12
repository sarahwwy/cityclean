package com.cityclean.crm.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("service_location")
public class ServiceLocation extends BaseTenantEntity {
    private Long customerId;
    private String label;
    private String address;
    private String district;
    private BigDecimal areaSqm;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String servicePreferences;
    private Integer isDefault;
}
