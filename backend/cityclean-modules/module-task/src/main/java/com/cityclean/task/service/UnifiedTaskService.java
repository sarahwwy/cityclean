package com.cityclean.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.enums.TaskSourceType;
import com.cityclean.common.enums.TaskStatus;
import com.cityclean.common.event.TaskStatusChangedEvent;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.common.util.GeoUtils;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.infra.notification.NotificationService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import com.cityclean.task.entity.*;
import com.cityclean.task.mapper.*;
import com.cityclean.tenant.context.TenantContextHolder;
import com.cityclean.tenant.redis.TenantRedisHelper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UnifiedTaskService {

    private final ServiceTaskMapper taskMapper;
    private final TaskAssignmentMapper assignmentMapper;
    private final TaskChecklistItemMapper checklistMapper;
    private final TaskMediaMapper mediaMapper;
    private final TaskEventLogMapper eventLogMapper;
    private final WorkScheduleMapper scheduleMapper;
    private final LeaveRecordMapper leaveMapper;
    private final AttendanceRecordMapper attendanceMapper;
    private final EmployeeMapper employeeMapper;
    private final TenantRedisHelper redisHelper;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    @Data
    public static class CreateTaskCmd {
        private TaskSourceType sourceType;
        private Long sourceId;
        private String title;
        private Long customerId;
        private Long projectId;
        private Long siteId;
        private String address;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private Integer geofenceRadiusMeters;
        private LocalDate scheduledDate;
        private LocalTime startTime;
        private LocalTime endTime;
        private String planSlotKey;
        private Long deptId;
        private Long teamId;
        private Long supervisorEmployeeId;
        private List<ChecklistSeed> checklistItems;
        private List<AssignmentInput> initialAssignments;
    }

    @Data
    public static class ChecklistSeed {
        private String areaName;
        private String itemTitle;

        public ChecklistSeed() {}

        public ChecklistSeed(String areaName, String itemTitle) {
            this.areaName = areaName;
            this.itemTitle = itemTitle;
        }
    }

    @Data
    public static class AssignmentInput {
        private Long employeeId;
        private String assignedArea;
        private Boolean isLeader;
    }

    /**
     * Creates a task in the unified center. Idempotent if planSlotKey is provided.
     */
    @Transactional
    public ServiceTask createTask(CreateTaskCmd cmd) {
        if (StringUtils.hasText(cmd.getPlanSlotKey())) {
            ServiceTask existing = taskMapper.selectOne(new LambdaQueryWrapper<ServiceTask>()
                    .eq(ServiceTask::getPlanSlotKey, cmd.getPlanSlotKey()));
            if (existing != null) {
                return existing;
            }
        }

        ServiceTask task = new ServiceTask();
        task.setTaskNo("TSK-" + LocalDate.now().toString().replace("-", "") + "-" + (10000 + new Random().nextInt(90000)));
        task.setSourceType(cmd.getSourceType().name());
        task.setSourceId(cmd.getSourceId());
        task.setTitle(cmd.getTitle());
        task.setCustomerId(cmd.getCustomerId());
        task.setProjectId(cmd.getProjectId());
        task.setSiteId(cmd.getSiteId());
        task.setAddress(cmd.getAddress());
        task.setLatitude(cmd.getLatitude());
        task.setLongitude(cmd.getLongitude());
        task.setGeofenceRadiusMeters(cmd.getGeofenceRadiusMeters() != null ? cmd.getGeofenceRadiusMeters() : 200);
        task.setScheduledDate(cmd.getScheduledDate());
        task.setStartTime(cmd.getStartTime());
        task.setEndTime(cmd.getEndTime());
        task.setPlanSlotKey(cmd.getPlanSlotKey());
        task.setTaskStatus(TaskStatus.PENDING_ASSIGN.name());
        task.setDeptId(cmd.getDeptId());
        task.setTeamId(cmd.getTeamId());
        task.setSupervisorEmployeeId(cmd.getSupervisorEmployeeId());
        task.setVersion(0);
        taskMapper.insert(task);

        if (cmd.getChecklistItems() != null) {
            int order = 1;
            for (ChecklistSeed seed : cmd.getChecklistItems()) {
                TaskChecklistItem item = new TaskChecklistItem();
                item.setTaskId(task.getId());
                item.setAreaName(StringUtils.hasText(seed.getAreaName()) ? seed.getAreaName() : "通用区域");
                item.setItemTitle(seed.getItemTitle());
                item.setSortOrder(order++);
                item.setCompleted(0);
                checklistMapper.insert(item);
            }
        }

        logTaskEvent(task.getId(), "CREATED", "创建任务：" + task.getTitle());

        if (cmd.getInitialAssignments() != null && !cmd.getInitialAssignments().isEmpty()) {
            assignEmployees(task.getId(), cmd.getInitialAssignments());
        }
        return taskMapper.selectById(task.getId());
    }

    /**
     * Multi-cleaner assignment with Redis lock + time-overlap conflict check against schedules & approved leaves.
     */
    @Transactional
    public Map<String, Object> assignEmployees(Long taskId, List<AssignmentInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请至少指定一名执行员工");
        }
        ServiceTask task = getTaskOrThrow(taskId);
        List<String> acquiredLocks = new ArrayList<>();
        Map<String, String> lockKeys = new LinkedHashMap<>();

        try {
            // 1. Acquire distributed lock per employee+date and check conflicts
            for (AssignmentInput input : inputs) {
                Employee emp = employeeMapper.selectById(input.getEmployeeId());
                if (emp == null || !"ACTIVE".equals(emp.getEmploymentStatus())) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "员工不存在或非在职状态: ID=" + input.getEmployeeId());
                }
                String lockKey = "emp:" + input.getEmployeeId() + ":" + task.getScheduledDate();
                String token = redisHelper.tryLock("dispatch", lockKey, Duration.ofSeconds(10));
                if (token == null) {
                    throw new BizException(ErrorCode.CONFLICT, "员工「" + emp.getFullName() + "」正在被其他调度操作锁定，请稍后重试");
                }
                lockKeys.put(lockKey, token);
                acquiredLocks.add(lockKey);

                checkScheduleConflict(emp, task.getScheduledDate(), task.getStartTime(), task.getEndTime(), task.getId());
            }

            // 2. Clear previous schedules/assignments for this task (re-dispatch safe)
            scheduleMapper.delete(new LambdaQueryWrapper<WorkSchedule>().eq(WorkSchedule::getRefId, taskId));
            assignmentMapper.delete(new LambdaQueryWrapper<TaskAssignment>().eq(TaskAssignment::getTaskId, taskId));

            // 3. Persist new assignments and schedules
            String schedType = TaskSourceType.HOME_ORDER.name().equals(task.getSourceType())
                    ? "HOME_TASK" : "COMMERCIAL_SHIFT";
            List<String> assignedNames = new ArrayList<>();
            for (int i = 0; i < inputs.size(); i++) {
                AssignmentInput in = inputs.get(i);
                Employee emp = employeeMapper.selectById(in.getEmployeeId());
                TaskAssignment ta = new TaskAssignment();
                ta.setTaskId(taskId);
                ta.setEmployeeId(in.getEmployeeId());
                ta.setAssignedArea(StringUtils.hasText(in.getAssignedArea()) ? in.getAssignedArea() : "全区域");
                ta.setIsLeader(Boolean.TRUE.equals(in.getIsLeader()) || (i == 0 && inputs.stream().noneMatch(x -> Boolean.TRUE.equals(x.getIsLeader()))) ? 1 : 0);
                ta.setAcceptStatus("PENDING");
                assignmentMapper.insert(ta);

                WorkSchedule ws = new WorkSchedule();
                ws.setEmployeeId(in.getEmployeeId());
                ws.setScheduleDate(task.getScheduledDate());
                ws.setStartTime(task.getStartTime());
                ws.setEndTime(task.getEndTime());
                ws.setScheduleType(schedType);
                ws.setRefId(taskId);
                ws.setTitle(task.getTitle() + " (" + ta.getAssignedArea() + ")");
                ws.setStatus("ACTIVE");
                scheduleMapper.insert(ws);

                assignedNames.add(emp.getFullName() + "[" + ta.getAssignedArea() + "]");
                notificationService.sendToEmployee(
                        emp.getId(),
                        "TASK_DISPATCH",
                        "新任务派单通知",
                        String.format("您有新任务「%s」（%s %s-%s），负责区域：%s",
                                task.getTitle(), task.getScheduledDate(), task.getStartTime(), task.getEndTime(), ta.getAssignedArea()),
                        "SERVICE_TASK",
                        taskId);
            }

            TaskStatus oldStatus = TaskStatus.valueOf(task.getTaskStatus());
            task.setTaskStatus(TaskStatus.ASSIGNED.name());
            taskMapper.updateById(task);

            String summary = "派单给: " + String.join("、", assignedNames);
            logTaskEvent(taskId, "ASSIGNED", summary);
            auditLogService.record("TASK", "DISPATCH", "SERVICE_TASK", taskId, summary);
            publishStatusEvent(task, oldStatus, TaskStatus.ASSIGNED, summary);

            return getTaskDetail(taskId);
        } finally {
            for (String k : acquiredLocks) {
                redisHelper.unlock("dispatch", k, lockKeys.get(k));
            }
        }
    }

    public void checkScheduleConflict(Employee emp, LocalDate date, LocalTime start, LocalTime end, Long excludeTaskId) {
        List<WorkSchedule> existing = scheduleMapper.selectList(new LambdaQueryWrapper<WorkSchedule>()
                .eq(WorkSchedule::getEmployeeId, emp.getId())
                .eq(WorkSchedule::getScheduleDate, date)
                .eq(WorkSchedule::getStatus, "ACTIVE"));
        for (WorkSchedule ws : existing) {
            if (excludeTaskId != null && excludeTaskId.equals(ws.getRefId()) && !"LEAVE".equals(ws.getScheduleType())) {
                continue;
            }
            if (ws.getStartTime().isBefore(end) && ws.getEndTime().isAfter(start)) {
                throw new BizException(ErrorCode.CONFLICT,
                        String.format("排班冲突：员工「%s」在 %s %s-%s 已有安排「%s」",
                                emp.getFullName(), date, ws.getStartTime(), ws.getEndTime(), ws.getTitle()));
            }
        }
    }

    public boolean hasScheduleConflict(Long employeeId, LocalDate date, LocalTime start, LocalTime end) {
        List<WorkSchedule> existing = scheduleMapper.selectList(new LambdaQueryWrapper<WorkSchedule>()
                .eq(WorkSchedule::getEmployeeId, employeeId)
                .eq(WorkSchedule::getScheduleDate, date)
                .eq(WorkSchedule::getStatus, "ACTIVE"));
        return existing.stream().anyMatch(ws -> ws.getStartTime().isBefore(end) && ws.getEndTime().isAfter(start));
    }

    @Transactional
    public Map<String, Object> respondAssignment(Long taskId, Long employeeId, boolean accept, String rejectReason) {
        ServiceTask task = getTaskOrThrow(taskId);
        TaskAssignment assignment = assignmentMapper.selectOne(new LambdaQueryWrapper<TaskAssignment>()
                .eq(TaskAssignment::getTaskId, taskId)
                .eq(TaskAssignment::getEmployeeId, employeeId));
        if (assignment == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "您不是该任务的指派人员");
        }
        assignment.setAcceptStatus(accept ? "ACCEPTED" : "REJECTED");
        assignment.setRejectReason(accept ? null : rejectReason);
        assignment.setRespondedAt(LocalDateTime.now());
        assignmentMapper.updateById(assignment);

        TaskStatus oldStatus = TaskStatus.valueOf(task.getTaskStatus());
        if (accept) {
            if (oldStatus == TaskStatus.ASSIGNED) {
                task.setTaskStatus(TaskStatus.ACCEPTED.name());
                taskMapper.updateById(task);
                publishStatusEvent(task, oldStatus, TaskStatus.ACCEPTED, "员工接单确认");
            }
            logTaskEvent(taskId, "ACCEPTED", "员工确认接单");
        } else {
            // Release schedule slot on rejection and revert task to PENDING_ASSIGN
            scheduleMapper.delete(new LambdaQueryWrapper<WorkSchedule>()
                    .eq(WorkSchedule::getRefId, taskId)
                    .eq(WorkSchedule::getEmployeeId, employeeId));
            task.setTaskStatus(TaskStatus.PENDING_ASSIGN.name());
            taskMapper.updateById(task);
            logTaskEvent(taskId, "REJECTED", "员工拒单: " + rejectReason);
            publishStatusEvent(task, oldStatus, TaskStatus.PENDING_ASSIGN, "员工拒单，退回待派单: " + rejectReason);
        }
        return getTaskDetail(taskId);
    }

    /**
     * GPS Point-in-time check-in with configurable geofence radius (default 200m).
     * Out-of-range check-in is allowed if exceptionReason is provided, flagged ABNORMAL_PENDING for supervisor approval.
     */
    @Transactional
    public AttendanceRecord checkIn(Long taskId,
                                    Long employeeId,
                                    BigDecimal lat,
                                    BigDecimal lng,
                                    String exceptionReason,
                                    String exceptionPhotoUrl) {
        ServiceTask task = getTaskOrThrow(taskId);
        TaskAssignment assignment = assignmentMapper.selectOne(new LambdaQueryWrapper<TaskAssignment>()
                .eq(TaskAssignment::getTaskId, taskId)
                .eq(TaskAssignment::getEmployeeId, employeeId));
        if (assignment == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "您未被指派执行此任务");
        }

        double distance = 0.0;
        int radius = task.getGeofenceRadiusMeters() != null ? task.getGeofenceRadiusMeters() : 200;
        boolean outOfRange = false;
        if (task.getLatitude() != null && task.getLongitude() != null && lat != null && lng != null) {
            distance = GeoUtils.distanceMeters(
                    task.getLatitude().doubleValue(), task.getLongitude().doubleValue(),
                    lat.doubleValue(), lng.doubleValue());
            outOfRange = distance > radius;
        }
        if (outOfRange && !StringUtils.hasText(exceptionReason)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    String.format("当前定位距离服务地点 %.0f 米（超出 %d 米电子围栏），请填写异常打卡说明后提交主管审批", distance, radius));
        }

        AttendanceRecord record = attendanceMapper.selectOne(new LambdaQueryWrapper<AttendanceRecord>()
                .eq(AttendanceRecord::getTaskId, taskId)
                .eq(AttendanceRecord::getEmployeeId, employeeId));
        if (record == null) {
            record = new AttendanceRecord();
            record.setEmployeeId(employeeId);
            record.setTaskId(taskId);
            record.setProjectId(task.getProjectId());
            if (TaskSourceType.HOME_ORDER.name().equals(task.getSourceType())) {
                record.setHomeOrderId(task.getSourceId());
            }
            WorkSchedule ws = scheduleMapper.selectOne(new LambdaQueryWrapper<WorkSchedule>()
                    .eq(WorkSchedule::getEmployeeId, employeeId)
                    .eq(WorkSchedule::getRefId, taskId)
                    .last("LIMIT 1"));
            if (ws != null) record.setScheduleId(ws.getId());
            record.setAttendanceDate(LocalDate.now());
        }

        record.setCheckInTime(LocalDateTime.now());
        record.setCheckInLat(lat);
        record.setCheckInLng(lng);
        record.setCheckInDistanceM(BigDecimal.valueOf(distance));
        record.setStatus(outOfRange ? "ABNORMAL_PENDING" : "NORMAL");
        record.setExceptionReason(outOfRange ? exceptionReason : null);
        record.setExceptionPhotoUrl(outOfRange ? exceptionPhotoUrl : null);

        if (record.getId() == null) {
            attendanceMapper.insert(record);
        } else {
            attendanceMapper.updateById(record);
        }

        if (outOfRange) {
            notificationService.sendToTenantAdmins(
                    "ATTENDANCE",
                    "异常 GPS 打卡待审批",
                    String.format("任务「%s」存在超围栏打卡（距离 %.0f 米），原因：%s", task.getTitle(), distance, exceptionReason),
                    "ATTENDANCE",
                    record.getId());
        }

        // Auto-accept if still pending & advance task to IN_PROGRESS
        if ("PENDING".equals(assignment.getAcceptStatus())) {
            assignment.setAcceptStatus("ACCEPTED");
            assignment.setRespondedAt(LocalDateTime.now());
            assignmentMapper.updateById(assignment);
        }
        TaskStatus oldStatus = TaskStatus.valueOf(task.getTaskStatus());
        if (oldStatus == TaskStatus.ASSIGNED || oldStatus == TaskStatus.ACCEPTED || oldStatus == TaskStatus.REJECTED) {
            task.setTaskStatus(TaskStatus.IN_PROGRESS.name());
            taskMapper.updateById(task);
            publishStatusEvent(task, oldStatus, TaskStatus.IN_PROGRESS,
                    outOfRange ? "员工异常GPS打卡开工（待审批）" : "员工GPS打卡到岗开工");
        }
        logTaskEvent(taskId, "CHECK_IN",
                String.format("GPS打卡到岗，距离 %.0f 米 (%s)", distance, outOfRange ? "超围栏待审: " + exceptionReason : "正常"));
        return record;
    }

    @Transactional
    public TaskChecklistItem toggleChecklist(Long taskId, Long itemId, boolean completed, Long employeeId) {
        getTaskOrThrow(taskId);
        TaskChecklistItem item = checklistMapper.selectById(itemId);
        if (item == null || !taskId.equals(item.getTaskId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "检查清单项不存在");
        }
        item.setCompleted(completed ? 1 : 0);
        item.setCompletedByEmployeeId(completed ? employeeId : null);
        item.setCompletedAt(completed ? LocalDateTime.now() : null);
        checklistMapper.updateById(item);
        return item;
    }

    @Transactional
    public TaskMedia addMedia(Long taskId, Long employeeId, String stage, Long fileId, String fileUrl, String caption) {
        getTaskOrThrow(taskId);
        TaskMedia media = new TaskMedia();
        media.setTaskId(taskId);
        media.setEmployeeId(employeeId);
        media.setMediaStage(StringUtils.hasText(stage) ? stage : "AFTER");
        media.setFileId(fileId);
        media.setFileUrl(fileUrl);
        media.setCaption(caption);
        mediaMapper.insert(media);
        logTaskEvent(taskId, "MEDIA_UPLOADED", "上传现场照片(" + media.getMediaStage() + "): " + (caption != null ? caption : ""));
        return media;
    }

    @Transactional
    public void reportIssue(Long taskId, Long employeeId, String detail, String fileUrl) {
        getTaskOrThrow(taskId);
        if (StringUtils.hasText(fileUrl)) {
            addMedia(taskId, employeeId, "ISSUE", null, fileUrl, detail);
        }
        logTaskEvent(taskId, "ISSUE_REPORTED", "现场异常上报: " + detail);
    }

    @Transactional
    public Map<String, Object> submitCompletion(Long taskId, Long employeeId, String notes, BigDecimal lat, BigDecimal lng) {
        ServiceTask task = getTaskOrThrow(taskId);
        AttendanceRecord att = attendanceMapper.selectOne(new LambdaQueryWrapper<AttendanceRecord>()
                .eq(AttendanceRecord::getTaskId, taskId)
                .eq(AttendanceRecord::getEmployeeId, employeeId));
        if (att != null && att.getCheckInTime() != null) {
            att.setCheckOutTime(LocalDateTime.now());
            att.setCheckOutLat(lat);
            att.setCheckOutLng(lng);
            long mins = Math.max(1, Duration.between(att.getCheckInTime(), att.getCheckOutTime()).toMinutes());
            att.setWorkMinutes((int) mins);
            attendanceMapper.updateById(att);
        }

        TaskStatus oldStatus = TaskStatus.valueOf(task.getTaskStatus());
        task.setTaskStatus(TaskStatus.SUBMITTED.name());
        task.setCompletionNotes(notes);
        taskMapper.updateById(task);

        logTaskEvent(taskId, "SUBMITTED", "员工提交完工: " + (notes != null ? notes : "全部完成"));
        publishStatusEvent(task, oldStatus, TaskStatus.SUBMITTED, notes);
        return getTaskDetail(taskId);
    }

    @Transactional
    public Map<String, Object> supervisorReview(Long taskId, boolean approved, String comment) {
        ServiceTask task = getTaskOrThrow(taskId);
        TaskStatus oldStatus = TaskStatus.valueOf(task.getTaskStatus());
        TaskStatus next = approved ? TaskStatus.COMPLETED : TaskStatus.REJECTED;
        task.setTaskStatus(next.name());
        taskMapper.updateById(task);

        logTaskEvent(taskId, approved ? "ACCEPTED_BY_SUPERVISOR" : "REJECTED_BY_SUPERVISOR",
                (approved ? "主管验收通过" : "主管验收退回返工") + (StringUtils.hasText(comment) ? ": " + comment : ""));
        auditLogService.record("TASK", approved ? "ACCEPT" : "REJECT", "SERVICE_TASK", taskId, comment);
        publishStatusEvent(task, oldStatus, next, comment);
        return getTaskDetail(taskId);
    }

    public List<Map<String, Object>> listTasks(String status, String sourceType, LocalDate date) {
        LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<>();
        // Data Scope enforcement
        LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
        if (user != null) {
            DataScopeType scope = user.getDataScope();
            if (scope == DataScopeType.DEPT && user.getDeptId() != null) {
                qw.eq(ServiceTask::getDeptId, user.getDeptId());
            } else if (scope == DataScopeType.TEAM && user.getTeamId() != null) {
                qw.eq(ServiceTask::getTeamId, user.getTeamId());
            } else if (scope == DataScopeType.SELF && user.getEmployeeId() != null) {
                List<Long> myTaskIds = assignmentMapper.selectList(new LambdaQueryWrapper<TaskAssignment>()
                        .eq(TaskAssignment::getEmployeeId, user.getEmployeeId()))
                        .stream().map(TaskAssignment::getTaskId).toList();
                if (myTaskIds.isEmpty()) return List.of();
                qw.in(ServiceTask::getId, myTaskIds);
            }
        }
        if (StringUtils.hasText(status)) qw.eq(ServiceTask::getTaskStatus, status);
        if (StringUtils.hasText(sourceType)) qw.eq(ServiceTask::getSourceType, sourceType);
        if (date != null) qw.eq(ServiceTask::getScheduledDate, date);

        List<ServiceTask> tasks = taskMapper.selectList(qw.orderByDesc(ServiceTask::getScheduledDate).orderByDesc(ServiceTask::getId));
        return enrichTasks(tasks);
    }

    public List<Map<String, Object>> listTasksBySource(TaskSourceType sourceType, Long sourceId) {
        List<ServiceTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ServiceTask>()
                .eq(ServiceTask::getSourceType, sourceType.name())
                .eq(ServiceTask::getSourceId, sourceId));
        return enrichTasks(tasks);
    }

    public List<Map<String, Object>> listEmployeeTasks(Long employeeId, LocalDate date) {
        List<TaskAssignment> myAssigns = assignmentMapper.selectList(new LambdaQueryWrapper<TaskAssignment>()
                .eq(TaskAssignment::getEmployeeId, employeeId));
        if (myAssigns.isEmpty()) return List.of();
        List<Long> taskIds = myAssigns.stream().map(TaskAssignment::getTaskId).distinct().toList();
        LambdaQueryWrapper<ServiceTask> qw = new LambdaQueryWrapper<ServiceTask>().in(ServiceTask::getId, taskIds);
        if (date != null) qw.eq(ServiceTask::getScheduledDate, date);
        List<ServiceTask> tasks = taskMapper.selectList(qw.orderByAsc(ServiceTask::getScheduledDate).orderByAsc(ServiceTask::getStartTime));
        return enrichTasks(tasks);
    }

    public Map<String, Object> getTaskDetail(Long taskId) {
        ServiceTask task = getTaskOrThrow(taskId);
        Map<String, Object> row = enrichTasks(List.of(task)).get(0);
        row.put("checklists", checklistMapper.selectList(new LambdaQueryWrapper<TaskChecklistItem>()
                .eq(TaskChecklistItem::getTaskId, taskId).orderByAsc(TaskChecklistItem::getSortOrder)));
        row.put("media", mediaMapper.selectList(new LambdaQueryWrapper<TaskMedia>()
                .eq(TaskMedia::getTaskId, taskId).orderByDesc(TaskMedia::getId)));
        row.put("attendance", attendanceMapper.selectList(new LambdaQueryWrapper<AttendanceRecord>()
                .eq(AttendanceRecord::getTaskId, taskId).orderByDesc(AttendanceRecord::getId)));
        row.put("logs", eventLogMapper.selectList(new LambdaQueryWrapper<TaskEventLog>()
                .eq(TaskEventLog::getTaskId, taskId).orderByDesc(TaskEventLog::getId)));
        return row;
    }

    private List<Map<String, Object>> enrichTasks(List<ServiceTask> tasks) {
        if (tasks.isEmpty()) return List.of();
        List<Long> ids = tasks.stream().map(ServiceTask::getId).toList();
        List<TaskAssignment> assigns = assignmentMapper.selectList(
                new LambdaQueryWrapper<TaskAssignment>().in(TaskAssignment::getTaskId, ids));
        List<TaskChecklistItem> allChk = checklistMapper.selectList(
                new LambdaQueryWrapper<TaskChecklistItem>().in(TaskChecklistItem::getTaskId, ids));
        List<Employee> allEmps = employeeMapper.selectList(null);
        Map<Long, Employee> empMap = allEmps.stream().collect(Collectors.toMap(Employee::getId, e -> e));

        Map<Long, List<Map<String, Object>>> assignByTask = new HashMap<>();
        for (TaskAssignment a : assigns) {
            Employee emp = empMap.get(a.getEmployeeId());
            Map<String, Object> am = new LinkedHashMap<>();
            am.put("id", a.getId());
            am.put("employeeId", a.getEmployeeId());
            am.put("employeeName", emp != null ? emp.getFullName() : "未知员工");
            am.put("employeePhone", emp != null ? emp.getPhone() : "");
            am.put("assignedArea", a.getAssignedArea());
            am.put("isLeader", a.getIsLeader());
            am.put("acceptStatus", a.getAcceptStatus());
            assignByTask.computeIfAbsent(a.getTaskId(), k -> new ArrayList<>()).add(am);
        }

        Map<Long, List<TaskChecklistItem>> chkByTask = allChk.stream()
                .collect(Collectors.groupingBy(TaskChecklistItem::getTaskId));

        List<Map<String, Object>> out = new ArrayList<>();
        for (ServiceTask t : tasks) {
            List<TaskChecklistItem> chks = chkByTask.getOrDefault(t.getId(), List.of());
            long doneCount = chks.stream().filter(c -> Integer.valueOf(1).equals(c.getCompleted())).count();
            int progress = chks.isEmpty() ? 0 : (int) Math.round(doneCount * 100.0 / chks.size());

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("taskNo", t.getTaskNo());
            m.put("sourceType", t.getSourceType());
            m.put("sourceId", t.getSourceId());
            m.put("title", t.getTitle());
            m.put("customerId", t.getCustomerId());
            m.put("projectId", t.getProjectId());
            m.put("siteId", t.getSiteId());
            m.put("address", t.getAddress());
            m.put("latitude", t.getLatitude());
            m.put("longitude", t.getLongitude());
            m.put("geofenceRadiusMeters", t.getGeofenceRadiusMeters());
            m.put("scheduledDate", t.getScheduledDate());
            m.put("startTime", t.getStartTime());
            m.put("endTime", t.getEndTime());
            m.put("taskStatus", t.getTaskStatus());
            m.put("completionNotes", t.getCompletionNotes());
            m.put("assignments", assignByTask.getOrDefault(t.getId(), List.of()));
            m.put("checklistTotal", chks.size());
            m.put("checklistCompleted", doneCount);
            m.put("progressPercent", progress);
            out.add(m);
        }
        return out;
    }

    public List<WorkSchedule> listSchedules(LocalDate from, LocalDate to, Long employeeId) {
        LambdaQueryWrapper<WorkSchedule> qw = new LambdaQueryWrapper<WorkSchedule>().eq(WorkSchedule::getStatus, "ACTIVE");
        if (from != null) qw.ge(WorkSchedule::getScheduleDate, from);
        if (to != null) qw.le(WorkSchedule::getScheduleDate, to);
        if (employeeId != null) qw.eq(WorkSchedule::getEmployeeId, employeeId);
        return scheduleMapper.selectList(qw.orderByAsc(WorkSchedule::getScheduleDate).orderByAsc(WorkSchedule::getStartTime));
    }

    public List<AttendanceRecord> listAttendance(LocalDate date, Long employeeId, String status) {
        LambdaQueryWrapper<AttendanceRecord> qw = new LambdaQueryWrapper<>();
        if (date != null) qw.eq(AttendanceRecord::getAttendanceDate, date);
        if (employeeId != null) qw.eq(AttendanceRecord::getEmployeeId, employeeId);
        if (StringUtils.hasText(status)) qw.eq(AttendanceRecord::getStatus, status);
        return attendanceMapper.selectList(qw.orderByDesc(AttendanceRecord::getId));
    }

    @Transactional
    public AttendanceRecord approveAttendance(Long attendanceId, boolean approved, String comment) {
        AttendanceRecord att = attendanceMapper.selectById(attendanceId);
        if (att == null) throw new BizException(ErrorCode.NOT_FOUND, "考勤记录不存在");
        att.setStatus(approved ? "APPROVED" : "REJECTED");
        att.setApproverUserId(SecurityContextHelper.getUserId());
        att.setApprovalComment(comment);
        attendanceMapper.updateById(att);
        auditLogService.record("WORKFORCE", approved ? "APPROVE_ATTENDANCE" : "REJECT_ATTENDANCE",
                "ATTENDANCE", attendanceId, comment);
        return att;
    }

    @Transactional
    public LeaveRecord createLeave(LeaveRecord req) {
        req.setApprovalStatus("PENDING");
        leaveMapper.insert(req);
        return req;
    }

    public List<LeaveRecord> listLeaves() {
        return leaveMapper.selectList(new LambdaQueryWrapper<LeaveRecord>().orderByDesc(LeaveRecord::getId));
    }

    @Transactional
    public LeaveRecord approveLeave(Long leaveId, boolean approved) {
        LeaveRecord leave = leaveMapper.selectById(leaveId);
        if (leave == null) throw new BizException(ErrorCode.NOT_FOUND, "请假记录不存在");
        leave.setApprovalStatus(approved ? "APPROVED" : "REJECTED");
        leave.setApproverUserId(SecurityContextHelper.getUserId());
        leaveMapper.updateById(leave);

        if (approved) {
            WorkSchedule ws = new WorkSchedule();
            ws.setEmployeeId(leave.getEmployeeId());
            ws.setScheduleDate(leave.getLeaveDate());
            ws.setStartTime(leave.getStartTime());
            ws.setEndTime(leave.getEndTime());
            ws.setScheduleType("LEAVE");
            ws.setRefId(leave.getId());
            ws.setTitle("请假(" + leave.getLeaveType() + ")");
            ws.setStatus("ACTIVE");
            scheduleMapper.insert(ws);
        }
        return leave;
    }

    public ServiceTask getTaskOrThrow(Long taskId) {
        ServiceTask t = taskMapper.selectById(taskId);
        if (t == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在");
        }
        return t;
    }

    private void logTaskEvent(Long taskId, String eventType, String detail) {
        LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
        TaskEventLog log = new TaskEventLog();
        log.setTaskId(taskId);
        log.setEventType(eventType);
        log.setDetail(detail);
        log.setOperatorUserId(user != null ? user.getUserId() : 0L);
        log.setOperatorName(user != null ? user.getRealName() : "SYSTEM");
        eventLogMapper.insert(log);
    }

    private void publishStatusEvent(ServiceTask task, TaskStatus oldStatus, TaskStatus newStatus, String remark) {
        LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
        eventPublisher.publishEvent(new TaskStatusChangedEvent(
                this,
                TenantContextHolder.getTenantId(),
                task.getId(),
                TaskSourceType.valueOf(task.getSourceType()),
                task.getSourceId(),
                oldStatus,
                newStatus,
                user != null ? user.getUserId() : 0L,
                remark
        ));
    }
}
