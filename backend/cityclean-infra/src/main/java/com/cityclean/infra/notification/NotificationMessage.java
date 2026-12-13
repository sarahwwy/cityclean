package com.cityclean.infra.notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationMessage implements Serializable {
    private Long tenantId;
    private Long recipientUserId;
    private Long recipientEmployeeId;
    private String category; // TASK_DISPATCH, COMPLAINT, LOW_STOCK, BILLING, ATTENDANCE, SYSTEM
    private String channel;  // IN_APP, WECHAT_SUBSCRIBE
    private String title;
    private String content;
    private String bizType;
    private Long bizId;
}
