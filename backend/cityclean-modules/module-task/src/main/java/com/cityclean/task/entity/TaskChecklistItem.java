package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("task_checklist_item")
public class TaskChecklistItem extends BaseTenantEntity {
    private Long taskId;
    private String areaName;
    private String itemTitle;
    private Integer sortOrder;
    private Integer completed;
    private Long completedByEmployeeId;
    private LocalDateTime completedAt;
}
