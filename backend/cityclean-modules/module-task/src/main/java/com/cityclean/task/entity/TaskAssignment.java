package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("task_assignment")
public class TaskAssignment extends BaseTenantEntity {
    private Long taskId;
    private Long employeeId;
    private String assignedArea;
    private Integer isLeader;
    private String acceptStatus; // PENDING, ACCEPTED, REJECTED
    private String rejectReason;
    private LocalDateTime respondedAt;
}
