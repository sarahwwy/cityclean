package com.cityclean.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseTenantEntity {
    private String username;
    private String phone;
    private String passwordHash;
    private String realName;
    private String userType; // PLATFORM_ADMIN, TENANT_USER
    private Long employeeId;
    private String wxOpenid;
    private String status;
}
