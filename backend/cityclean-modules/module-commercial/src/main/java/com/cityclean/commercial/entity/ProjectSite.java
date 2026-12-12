package com.cityclean.commercial.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("project_site")
public class ProjectSite extends BaseTenantEntity {
    private Long projectId;
    private String siteName;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private Integer geofenceRadiusMeters;
    private String areaSummary;
    private String status;
}
