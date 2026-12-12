package com.cityclean.task.controller;

import com.cityclean.common.api.Result;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.TaskChecklistItem;
import com.cityclean.task.entity.TaskMedia;
import com.cityclean.task.service.UnifiedTaskService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/mp")
@RequiredArgsConstructor
public class EmployeeMobileController {

    private final UnifiedTaskService taskService;

    private Long requireEmployeeId() {
        Long empId = SecurityContextHelper.getEmployeeId();
        if (empId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定员工档案，请使用保洁员账号登录移动端");
        }
        return empId;
    }

    @GetMapping("/workbench")
    public Result<Map<String, Object>> workbench(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        Long empId = requireEmployeeId();
        LocalDate targetDate = date != null ? date : LocalDate.now();
        List<Map<String, Object>> todayTasks = taskService.listEmployeeTasks(empId, targetDate);
        List<Map<String, Object>> allMyTasks = taskService.listEmployeeTasks(empId, null);
        List<AttendanceRecord> todayAtt = taskService.listAttendance(targetDate, empId, null);

        int totalMinutes = todayAtt.stream().mapToInt(a -> a.getWorkMinutes() != null ? a.getWorkMinutes() : 0).sum();
        long completedCount = todayTasks.stream()
                .filter(t -> "COMPLETED".equals(t.get("taskStatus")) || "SUBMITTED".equals(t.get("taskStatus"))).count();
        long inProgressCount = todayTasks.stream().filter(t -> "IN_PROGRESS".equals(t.get("taskStatus"))).count();
        long pendingCount = todayTasks.size() - completedCount - inProgressCount;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("date", targetDate);
        data.put("employeeName", SecurityContextHelper.getCurrentUser().getRealName());
        data.put("todayTotal", todayTasks.size());
        data.put("completedCount", completedCount);
        data.put("inProgressCount", inProgressCount);
        data.put("pendingCount", pendingCount);
        data.put("todayWorkHours", Math.round(totalMinutes / 6.0) / 10.0);
        data.put("todayTasks", todayTasks);
        data.put("upcomingTasks", allMyTasks);
        return Result.ok(data);
    }

    @GetMapping("/tasks/{id}")
    public Result<Map<String, Object>> taskDetail(@PathVariable Long id) {
        requireEmployeeId();
        return Result.ok(taskService.getTaskDetail(id));
    }

    @PostMapping("/tasks/{id}/respond")
    public Result<Map<String, Object>> respond(@PathVariable Long id, @RequestBody RespondReq req) {
        return Result.ok(taskService.respondAssignment(id, requireEmployeeId(),
                Boolean.TRUE.equals(req.getAccept()), req.getRejectReason()));
    }

    @PostMapping("/tasks/{id}/check-in")
    public Result<AttendanceRecord> checkIn(@PathVariable Long id, @RequestBody CheckInReq req) {
        return Result.ok(taskService.checkIn(id, requireEmployeeId(),
                req.getLatitude(), req.getLongitude(), req.getExceptionReason(), req.getExceptionPhotoUrl()));
    }

    @PostMapping("/tasks/{id}/checklist/{itemId}")
    public Result<TaskChecklistItem> toggleChecklist(@PathVariable Long id,
                                                     @PathVariable Long itemId,
                                                     @RequestBody ToggleReq req) {
        return Result.ok(taskService.toggleChecklist(id, itemId, Boolean.TRUE.equals(req.getCompleted()), requireEmployeeId()));
    }

    @PostMapping("/tasks/{id}/media")
    public Result<TaskMedia> addMedia(@PathVariable Long id, @RequestBody MediaReq req) {
        return Result.ok(taskService.addMedia(id, requireEmployeeId(),
                req.getMediaStage(), req.getFileId(), req.getFileUrl(), req.getCaption()));
    }

    @PostMapping("/tasks/{id}/issue")
    public Result<Void> reportIssue(@PathVariable Long id, @RequestBody IssueReq req) {
        taskService.reportIssue(id, requireEmployeeId(), req.getDetail(), req.getFileUrl());
        return Result.ok();
    }

    @PostMapping("/tasks/{id}/complete")
    public Result<Map<String, Object>> complete(@PathVariable Long id, @RequestBody CompleteReq req) {
        return Result.ok(taskService.submitCompletion(id, requireEmployeeId(),
                req.getNotes(), req.getLatitude(), req.getLongitude()));
    }

    @GetMapping("/attendance")
    public Result<List<AttendanceRecord>> myAttendance() {
        return Result.ok(taskService.listAttendance(null, requireEmployeeId(), null));
    }

    @Data
    public static class RespondReq {
        private Boolean accept;
        private String rejectReason;
    }

    @Data
    public static class CheckInReq {
        private BigDecimal latitude;
        private BigDecimal longitude;
        private String exceptionReason;
        private String exceptionPhotoUrl;
    }

    @Data
    public static class ToggleReq {
        private Boolean completed;
    }

    @Data
    public static class MediaReq {
        private String mediaStage;
        private Long fileId;
        private String fileUrl;
        private String caption;
    }

    @Data
    public static class IssueReq {
        private String detail;
        private String fileUrl;
    }

    @Data
    public static class CompleteReq {
        private String notes;
        private BigDecimal latitude;
        private BigDecimal longitude;
    }
}
