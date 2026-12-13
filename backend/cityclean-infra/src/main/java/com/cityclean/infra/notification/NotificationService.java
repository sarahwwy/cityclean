package com.cityclean.infra.notification;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Multi-tenant safe RabbitMQ asynchronous notification producer & consumer.
 * Always propagates X-Tenant-Id header across AMQP messages and restores TenantContextHolder before persistence.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final RabbitTemplate rabbitTemplate;
    private final NotificationMapper notificationMapper;

    public void sendToTenantAdmins(String category, String title, String content, String bizType, Long bizId) {
        publish(NotificationMessage.builder()
                .tenantId(resolveTenantId())
                .category(category)
                .channel("IN_APP")
                .title(title)
                .content(content)
                .bizType(bizType)
                .bizId(bizId)
                .build());
    }

    public void sendToEmployee(Long employeeId, String category, String title, String content, String bizType, Long bizId) {
        publish(NotificationMessage.builder()
                .tenantId(resolveTenantId())
                .recipientEmployeeId(employeeId)
                .category(category)
                .channel("WECHAT_SUBSCRIBE")
                .title(title)
                .content(content)
                .bizType(bizType)
                .bizId(bizId)
                .build());
    }

    public void publish(NotificationMessage msg) {
        if (msg.getTenantId() == null) {
            msg.setTenantId(resolveTenantId());
        }
        if (msg.getTenantId() == null) {
            log.warn("Skip notification publish without tenantId: {}", msg.getTitle());
            return;
        }
        String routingKey = "notify." + (msg.getCategory() != null ? msg.getCategory().toLowerCase() : "system");
        try {
            rabbitTemplate.convertAndSend(RabbitMqConfig.EVENTS_EXCHANGE, routingKey, msg, amqpMsg -> {
                amqpMsg.getMessageProperties().setHeader("X-Tenant-Id", msg.getTenantId());
                return amqpMsg;
            });
        } catch (Exception ex) {
            log.warn("RabbitMQ unavailable ({}), falling back to synchronous notification persistence", ex.getMessage());
            persistNotification(msg);
        }
    }

    @RabbitListener(queues = RabbitMqConfig.NOTIFICATION_QUEUE)
    public void onNotificationMessage(NotificationMessage msg,
                                      @Header(name = "X-Tenant-Id", required = false) Long headerTenantId) {
        Long tid = headerTenantId != null ? headerTenantId : msg.getTenantId();
        if (tid == null) {
            log.warn("Dropped AMQP notification without tenantId: {}", msg);
            return;
        }
        msg.setTenantId(tid);
        persistNotification(msg);
        if ("WECHAT_SUBSCRIBE".equals(msg.getChannel()) && msg.getRecipientEmployeeId() != null) {
            log.info("[WeChat Subscribe Stub] tenant={} emp={} title='{}'", tid, msg.getRecipientEmployeeId(), msg.getTitle());
        }
    }

    private void persistNotification(NotificationMessage msg) {
        TenantContextHolder.runWithTenant(msg.getTenantId(), () -> {
            Notification n = new Notification();
            n.setTenantId(msg.getTenantId());
            n.setRecipientUserId(msg.getRecipientUserId());
            n.setRecipientEmployeeId(msg.getRecipientEmployeeId());
            n.setCategory(msg.getCategory() != null ? msg.getCategory() : "SYSTEM");
            n.setChannel(msg.getChannel() != null ? msg.getChannel() : "IN_APP");
            n.setTitle(msg.getTitle());
            n.setContent(msg.getContent());
            n.setBizType(msg.getBizType());
            n.setBizId(msg.getBizId());
            n.setIsRead(0);
            n.setDeliveryStatus("DELIVERED");
            notificationMapper.insert(n);
        });
    }

    public List<Notification> listForTenantAdmin(Boolean unreadOnly) {
        Long userId = SecurityContextHelper.getUserId();
        LambdaQueryWrapper<Notification> qw = new LambdaQueryWrapper<Notification>()
                .and(w -> w.isNull(Notification::getRecipientUserId).isNull(Notification::getRecipientEmployeeId)
                        .or().eq(Notification::getRecipientUserId, userId));
        if (Boolean.TRUE.equals(unreadOnly)) {
            qw.eq(Notification::getIsRead, 0);
        }
        return notificationMapper.selectList(qw.orderByDesc(Notification::getId).last("LIMIT 60"));
    }

    public long countUnreadForTenantAdmin() {
        Long userId = SecurityContextHelper.getUserId();
        return notificationMapper.selectCount(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getIsRead, 0)
                .and(w -> w.isNull(Notification::getRecipientUserId).isNull(Notification::getRecipientEmployeeId)
                        .or().eq(Notification::getRecipientUserId, userId)));
    }

    public List<Notification> listForEmployee(Long employeeId) {
        return notificationMapper.selectList(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getRecipientEmployeeId, employeeId)
                .orderByDesc(Notification::getId)
                .last("LIMIT 40"));
    }

    public void markRead(Long id) {
        Notification n = notificationMapper.selectById(id);
        if (n != null && !Integer.valueOf(1).equals(n.getIsRead())) {
            n.setIsRead(1);
            n.setReadAt(LocalDateTime.now());
            notificationMapper.updateById(n);
        }
    }

    public void markAllReadForTenantAdmin() {
        Long userId = SecurityContextHelper.getUserId();
        notificationMapper.update(null, new LambdaUpdateWrapper<Notification>()
                .set(Notification::getIsRead, 1)
                .set(Notification::getReadAt, LocalDateTime.now())
                .eq(Notification::getIsRead, 0)
                .and(w -> w.isNull(Notification::getRecipientUserId).isNull(Notification::getRecipientEmployeeId)
                        .or().eq(Notification::getRecipientUserId, userId)));
    }

    private Long resolveTenantId() {
        Long tid = TenantContextHolder.getTenantId();
        if (tid != null) return tid;
        var user = SecurityContextHelper.getCurrentUserOrNull();
        return user != null ? user.getTenantId() : null;
    }
}
