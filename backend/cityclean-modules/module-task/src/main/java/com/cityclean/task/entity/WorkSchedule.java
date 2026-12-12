package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("work_schedule")
public class WorkSchedule extends BaseTenantEntity {
    private Long employeeId;
    private LocalDate scheduleDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private String scheduleType; // HOME_TASK, COMMERCIAL_SHIFT, LEAVE
    private Long refId;
    private String title;
    private String status; // ACTIVE, CANCELLED
}
