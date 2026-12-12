package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("rectification")
public class Rectification extends BaseTenantEntity {
    private Long inspectionId;
    private Long projectId;
    private Long siteId;
    private Long assigneeEmployeeId;
    private String issueDescription;
    private LocalDateTime dueAt;
    private Long rectificationTaskId;
    private String status; // OPEN, SUBMITTED, VERIFIED, CLOSED
    private String recheckComment;
    private LocalDateTime recheckedAt;
}
