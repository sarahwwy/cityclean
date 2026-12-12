package com.cityclean.common.event;

import com.cityclean.common.enums.TaskSourceType;
import com.cityclean.common.enums.TaskStatus;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class TaskStatusChangedEvent extends ApplicationEvent {
    private final Long tenantId;
    private final Long taskId;
    private final TaskSourceType sourceType;
    private final Long sourceId;
    private final TaskStatus oldStatus;
    private final TaskStatus newStatus;
    private final Long operatorUserId;
    private final String remark;

    public TaskStatusChangedEvent(Object source,
                                  Long tenantId,
                                  Long taskId,
                                  TaskSourceType sourceType,
                                  Long sourceId,
                                  TaskStatus oldStatus,
                                  TaskStatus newStatus,
                                  Long operatorUserId,
                                  String remark) {
        super(source);
        this.tenantId = tenantId;
        this.taskId = taskId;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.operatorUserId = operatorUserId;
        this.remark = remark;
    }
}
