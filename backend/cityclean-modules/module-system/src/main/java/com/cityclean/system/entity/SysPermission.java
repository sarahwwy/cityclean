package com.cityclean.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_permission")
public class SysPermission extends BaseEntity {
    private String permCode;
    private String permName;
    private String permType; // MENU, BUTTON, API
    private Long parentId;
    private String routePath;
    private String featureCode;
    private Integer sortOrder;
}
