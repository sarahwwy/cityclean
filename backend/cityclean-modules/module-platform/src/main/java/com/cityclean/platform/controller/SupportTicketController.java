package com.cityclean.platform.controller;

import com.cityclean.common.api.Result;
import com.cityclean.platform.entity.SupportTicket;
import com.cityclean.platform.service.SupportTicketService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class SupportTicketController {

    private final SupportTicketService ticketService;

    @GetMapping("/api/v1/tenant/support/tickets")
    public Result<List<SupportTicket>> listMine() {
        return Result.ok(ticketService.listTenantTickets());
    }

    @PostMapping("/api/v1/tenant/support/tickets")
    public Result<SupportTicket> submit(@RequestBody CreateTicketReq req) {
        return Result.ok(ticketService.createTenantTicket(req.getCategory(), req.getSubject(), req.getContent()));
    }

    @GetMapping("/api/v1/platform/support/tickets")
    public Result<List<Map<String, Object>>> listAll() {
        return Result.ok(ticketService.listAllTicketsForPlatform());
    }

    @PostMapping("/api/v1/platform/support/tickets/{id}/reply")
    public Result<SupportTicket> reply(@PathVariable Long id, @RequestBody ReplyReq req) {
        return Result.ok(ticketService.replyTicket(id, req.getReply(), req.getStatus()));
    }

    @Data
    public static class CreateTicketReq {
        private String category;
        private String subject;
        private String content;
    }

    @Data
    public static class ReplyReq {
        private String reply;
        private String status;
    }
}
