package com.cityclean.org.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("employee")
public class Employee extends BaseTenantEntity {
    private String empNo;
    private String fullName;
    private String phone;
    private String jobTitle;
    private Long deptId;
    private Long teamId;
    private String skillsCsv;
    private String certifications;
    private BigDecimal hourlyRate;
    private BigDecimal pieceCommissionRate;
    private LocalDate hireDate;
    private String employmentStatus; // ACTIVE, ON_LEAVE, RESIGNED
    private Long userId; // Optional link to sys_user
}
