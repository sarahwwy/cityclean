package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cleaning_project")
public class CleaningProject extends BaseTenantEntity {
    private Long contractId;
    private Long customerId;
    private String projectCode;
    private String projectName;
    private Long deptId;
    private Long teamId;
    private Long managerEmployeeId;
    private Long supervisorEmployeeId;
    private BigDecimal monthlyBudget;
    private Integer headcount;
    private String status;
}
