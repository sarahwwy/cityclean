package com.cityclean.infra.notification;

import com.cityclean.common.api.Result;
import com.cityclean.security.context.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping("/api/v1/tenant/notifications")
    public Result<List<Notification>> listTenant(@RequestParam(required = false) Boolean unreadOnly) {
        return Result.ok(notificationService.listForTenantAdmin(unreadOnly));
    }

    @GetMapping("/api/v1/tenant/notifications/unread-count")
    public Result<Map<String, Long>> unreadCount() {
        return Result.ok(Map.of("count", notificationService.countUnreadForTenantAdmin()));
    }

    @PostMapping("/api/v1/tenant/notifications/{id}/read")
    public Result<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(id);
        return Result.ok();
    }

    @PostMapping("/api/v1/tenant/notifications/read-all")
    public Result<Void> markAllRead() {
        notificationService.markAllReadForTenantAdmin();
        return Result.ok();
    }

    @GetMapping("/api/v1/mp/notifications")
    public Result<List<Notification>> listEmployee() {
        Long empId = SecurityContextHelper.getEmployeeId();
        if (empId == null) return Result.ok(List.of());
        return Result.ok(notificationService.listForEmployee(empId));
    }

    @PostMapping("/api/v1/mp/notifications/{id}/read")
    public Result<Void> markReadMp(@PathVariable Long id) {
        notificationService.markRead(id);
        return Result.ok();
    }
}
