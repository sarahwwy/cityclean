package com.cityclean.infra.notification;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("notification")
public class Notification extends BaseTenantEntity {
    private Long recipientUserId;
    private Long recipientEmployeeId;
    private String category;
    private String channel;
    private String title;
    private String content;
    private String bizType;
    private Long bizId;
    private Integer isRead;
    private LocalDateTime readAt;
    private String deliveryStatus;
}
