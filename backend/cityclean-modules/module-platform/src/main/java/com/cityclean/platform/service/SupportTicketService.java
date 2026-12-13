package com.cityclean.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.infra.notification.NotificationService;
import com.cityclean.platform.entity.SupportTicket;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.mapper.SupportTicketMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SupportTicketService {

    private final SupportTicketMapper ticketMapper;
    private final PlatformTenantService platformTenantService;
    private final NotificationService notificationService;

    public List<SupportTicket> listTenantTickets() {
        return ticketMapper.selectList(new LambdaQueryWrapper<SupportTicket>().orderByDesc(SupportTicket::getId));
    }

    public SupportTicket createTenantTicket(String category, String subject, String content) {
        LoginUser user = SecurityContextHelper.getCurrentUser();
        SupportTicket t = new SupportTicket();
        t.setTicketNo("SUP-" + LocalDate.now().toString().replace("-", "") + "-" + (1000 + new Random().nextInt(9000)));
        t.setCategory(StringUtils.hasText(category) ? category : "SUPPORT");
        t.setSubject(subject);
        t.setContent(content);
        t.setSubmitterUserId(user.getUserId());
        t.setSubmitterName(user.getRealName());
        t.setStatus("OPEN");
        ticketMapper.insert(t);
        return t;
    }

    public List<Map<String, Object>> listAllTicketsForPlatform() {
        List<SupportTicket> tickets = TenantContextHolder.callIgnoreTenant(() ->
                ticketMapper.selectList(new LambdaQueryWrapper<SupportTicket>().orderByDesc(SupportTicket::getId)));
        Map<Long, String> tenantNames = platformTenantService.listActiveTenants().stream()
                .collect(Collectors.toMap(Tenant::getId, Tenant::getCompanyName, (a, b) -> a));

        List<Map<String, Object>> out = new ArrayList<>();
        for (SupportTicket t : tickets) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("ticketNo", t.getTicketNo());
            m.put("tenantId", t.getTenantId());
            m.put("companyName", tenantNames.getOrDefault(t.getTenantId(), "租户 #" + t.getTenantId()));
            m.put("category", t.getCategory());
            m.put("subject", t.getSubject());
            m.put("content", t.getContent());
            m.put("submitterName", t.getSubmitterName());
            m.put("status", t.getStatus());
            m.put("platformReply", t.getPlatformReply());
            m.put("repliedAt", t.getRepliedAt());
            m.put("createdAt", t.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    public SupportTicket replyTicket(Long id, String reply, String status) {
        SupportTicket ticket = TenantContextHolder.callIgnoreTenant(() -> ticketMapper.selectById(id));
        if (ticket == null) throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        ticket.setPlatformReply(reply);
        ticket.setStatus(StringUtils.hasText(status) ? status : "RESOLVED");
        ticket.setRepliedAt(LocalDateTime.now());
        TenantContextHolder.callIgnoreTenant(() -> ticketMapper.updateById(ticket));

        // Deliver reply back to that tenant via RabbitMQ
        TenantContextHolder.runWithTenant(ticket.getTenantId(), () ->
                notificationService.sendToTenantAdmins(
                        "SYSTEM",
                        "SaaS 平台工单回复：" + ticket.getSubject(),
                        "平台已回复工单 " + ticket.getTicketNo() + "：" + reply,
                        "SUPPORT_TICKET",
                        ticket.getId()));
        return ticket;
    }
}
