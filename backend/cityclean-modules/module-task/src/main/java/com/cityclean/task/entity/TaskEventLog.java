package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("task_event_log")
public class TaskEventLog extends BaseTenantEntity {
    private Long taskId;
    private String eventType;
    private String detail;
    private Long operatorUserId;
    private String operatorName;
}
