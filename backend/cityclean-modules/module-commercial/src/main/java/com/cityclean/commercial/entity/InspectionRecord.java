package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("inspection_record")
public class InspectionRecord extends BaseTenantEntity {
    private Long projectId;
    private Long siteId;
    private Long taskId;
    private Long inspectorEmployeeId;
    private String inspectorName;
    private Integer score;
    private Integer passed;
    private String issuesFound;
    private String photoUrlsJson;
    private LocalDateTime inspectedAt;
}
