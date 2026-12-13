package com.cityclean.platform.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("support_ticket")
public class SupportTicket extends BaseTenantEntity {
    private String ticketNo;
    private String category; // UPGRADE, QUOTA, BUG, SUPPORT
    private String subject;
    private String content;
    private Long submitterUserId;
    private String submitterName;
    private String status; // OPEN, IN_PROGRESS, RESOLVED, CLOSED
    private String platformReply;
    private LocalDateTime repliedAt;
}
