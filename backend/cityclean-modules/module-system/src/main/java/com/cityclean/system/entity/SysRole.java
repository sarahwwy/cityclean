package com.cityclean.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class SysRole extends BaseTenantEntity {
    private String roleCode;
    private String roleName;
    private String dataScope; // ALL, DEPT, TEAM, SELF
    private Integer isBuiltin;
    private String status;
}
