package com.cityclean.org.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("team")
public class Team extends BaseTenantEntity {
    private String teamCode;
    private String teamName;
    private Long deptId;
    private Long leaderEmployeeId;
    private String serviceArea;
    private String status;
}
