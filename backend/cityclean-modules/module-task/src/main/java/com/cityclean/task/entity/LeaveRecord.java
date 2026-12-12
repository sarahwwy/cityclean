package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("leave_record")
public class LeaveRecord extends BaseTenantEntity {
    private Long employeeId;
    private String leaveType;
    private LocalDate leaveDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private String reason;
    private String approvalStatus; // PENDING, APPROVED, REJECTED
    private Long approverUserId;
}
