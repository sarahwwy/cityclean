package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("task_media")
public class TaskMedia extends BaseTenantEntity {
    private Long taskId;
    private Long employeeId;
    private String mediaStage; // BEFORE, AFTER, ISSUE, INSPECTION
    private Long fileId;
    private String fileUrl;
    private String caption;
}
