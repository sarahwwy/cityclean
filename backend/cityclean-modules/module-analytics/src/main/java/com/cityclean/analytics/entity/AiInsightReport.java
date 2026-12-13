package com.cityclean.analytics.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ai_insight_report")
public class AiInsightReport extends BaseTenantEntity {
    private String reportPeriod;
    private Integer healthScore;
    private String summaryText;
    private String insightsJson;
    private String generatedBy;
    private String operatorName;
}
