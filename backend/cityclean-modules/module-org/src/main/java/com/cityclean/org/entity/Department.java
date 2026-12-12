package com.cityclean.org.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("department")
public class Department extends BaseTenantEntity {
    private String deptCode;
    private String deptName;
    private Long parentId;
    private Long managerEmployeeId;
    private String status;
}
