package com.cityclean.infra.audit;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("operation_log")
public class OperationLog extends BaseEntity {
    private Long tenantId;
    private Long operatorUserId;
    private String operatorName;
    private String module;
    private String action;
    private String targetType;
    private String targetId;
    private String detail;
}
