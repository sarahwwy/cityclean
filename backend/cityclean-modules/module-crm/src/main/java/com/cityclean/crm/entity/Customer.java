package com.cityclean.crm.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("customer")
public class Customer extends BaseTenantEntity {
    private String customerCode;
    private String customerType; // HOME, ENTERPRISE
    private String customerName;
    private String contactName;
    private String phone;
    private String levelTag; // NORMAL, VIP, KEY_ACCOUNT
    private String sourceChannel;
    private String notes;
    private String status;
}
