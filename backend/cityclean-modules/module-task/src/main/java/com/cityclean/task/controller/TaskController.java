package com.cityclean.task.controller;

import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.security.feature.RequireFeature;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.LeaveRecord;
import com.cityclean.task.entity.WorkSchedule;
import com.cityclean.task.service.UnifiedTaskService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant")
@RequireFeature(FeatureCode.WORKFORCE)
@RequiredArgsConstructor
public class TaskController {

    private final UnifiedTaskService taskService;

    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> listTasks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(taskService.listTasks(status, sourceType, date));
    }

    @GetMapping("/tasks/{id}")
    public Result<Map<String, Object>> taskDetail(@PathVariable Long id) {
        return Result.ok(taskService.getTaskDetail(id));
    }

    @PostMapping("/tasks/{id}/assign")
    @PreAuthorize("hasAuthority('task:dispatch')")
    public Result<Map<String, Object>> assign(@PathVariable Long id,
                                              @RequestBody List<UnifiedTaskService.AssignmentInput> inputs) {
        return Result.ok(taskService.assignEmployees(id, inputs));
    }

    @PostMapping("/tasks/{id}/review")
    @PreAuthorize("hasAuthority('task:accept')")
    public Result<Map<String, Object>> review(@PathVariable Long id, @RequestBody ReviewReq req) {
        return Result.ok(taskService.supervisorReview(id, Boolean.TRUE.equals(req.getApproved()), req.getComment()));
    }

    @GetMapping("/workforce/schedules")
    public Result<List<WorkSchedule>> listSchedules(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long employeeId) {
        return Result.ok(taskService.listSchedules(from, to, employeeId));
    }

    @GetMapping("/workforce/attendance")
    public Result<List<AttendanceRecord>> listAttendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status) {
        return Result.ok(taskService.listAttendance(date, employeeId, status));
    }

    @PostMapping("/workforce/attendance/{id}/approve")
    @PreAuthorize("hasAuthority('workforce:approve')")
    public Result<AttendanceRecord> approveAttendance(@PathVariable Long id, @RequestBody ReviewReq req) {
        return Result.ok(taskService.approveAttendance(id, Boolean.TRUE.equals(req.getApproved()), req.getComment()));
    }

    @GetMapping("/workforce/leaves")
    public Result<List<LeaveRecord>> listLeaves() {
        return Result.ok(taskService.listLeaves());
    }

    @PostMapping("/workforce/leaves")
    public Result<LeaveRecord> createLeave(@RequestBody LeaveRecord req) {
        return Result.ok(taskService.createLeave(req));
    }

    @PostMapping("/workforce/leaves/{id}/approve")
    @PreAuthorize("hasAuthority('workforce:approve')")
    public Result<LeaveRecord> approveLeave(@PathVariable Long id, @RequestBody ReviewReq req) {
        return Result.ok(taskService.approveLeave(id, Boolean.TRUE.equals(req.getApproved())));
    }

    @Data
    public static class ReviewReq {
        private Boolean approved;
        private String comment;
    }
}
