package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("service_plan")
public class ServicePlan extends BaseTenantEntity {
    private Long projectId;
    private Long siteId;
    private String planName;
    private String areaName;
    private String serviceContent;
    private String frequency; // DAILY, WEEKLY, MONTHLY
    private String weekDaysCsv;
    private Integer monthDay;
    private LocalTime startTime;
    private LocalTime endTime;
    private String checklistJson;
    private Long defaultTeamId;
    private String defaultEmployeeIdsCsv;
    private Integer enabled;
}
