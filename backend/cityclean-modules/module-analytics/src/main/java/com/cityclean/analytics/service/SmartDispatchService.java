package com.cityclean.analytics.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.commercial.entity.CustomerComplaint;
import com.cityclean.commercial.mapper.CustomerComplaintMapper;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.common.util.GeoUtils;
import com.cityclean.crm.entity.ServiceLocation;
import com.cityclean.crm.mapper.ServiceLocationMapper;
import com.cityclean.home.entity.CleaningService;
import com.cityclean.home.entity.HomeOrder;
import com.cityclean.home.mapper.CleaningServiceMapper;
import com.cityclean.home.mapper.HomeOrderMapper;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.LeaveRecord;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.entity.TaskAssignment;
import com.cityclean.task.entity.WorkSchedule;
import com.cityclean.task.mapper.AttendanceRecordMapper;
import com.cityclean.task.mapper.LeaveRecordMapper;
import com.cityclean.task.mapper.ServiceTaskMapper;
import com.cityclean.task.mapper.TaskAssignmentMapper;
import com.cityclean.task.mapper.WorkScheduleMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Multi-factor Smart Dispatch Recommendation Engine.
 * Evaluates hard availability (schedule overlap + approved leave), skill match,
 * GPS proximity (Haversine), daily workload balance, quality/complaint history,
 * and repeat-customer affinity.
 */
@Service
@RequiredArgsConstructor
public class SmartDispatchService {

    private static final List<String> DOMAIN_KEYWORDS = List.of(
            "深度保洁", "日常保洁", "开荒", "擦玻璃", "玻璃", "油烟机", "家电", "除螨",
            "商业", "写字楼", "物业", "驻场", "巡检", "石材", "抛光", "消毒", "整改", "设备", "维修", "保洁"
    );

    private final EmployeeMapper employeeMapper;
    private final HomeOrderMapper homeOrderMapper;
    private final CleaningServiceMapper cleaningServiceMapper;
    private final ServiceLocationMapper serviceLocationMapper;
    private final ServiceTaskMapper taskMapper;
    private final TaskAssignmentMapper assignmentMapper;
    private final WorkScheduleMapper scheduleMapper;
    private final LeaveRecordMapper leaveMapper;
    private final AttendanceRecordMapper attendanceMapper;
    private final CustomerComplaintMapper complaintMapper;

    @Data
    public static class RecommendRequest {
        private LocalDate scheduledDate;
        private LocalTime startTime;
        private LocalTime endTime;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private String keywords;
        private Long customerId;
        private Integer requiredStaff;
        private Long ignoreTaskId;
        private String contextLabel;
    }

    public Map<String, Object> recommendForHomeOrder(Long orderId) {
        HomeOrder order = homeOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "家庭保洁订单不存在: " + orderId);
        }
        CleaningService svc = order.getServiceId() != null ? cleaningServiceMapper.selectById(order.getServiceId()) : null;
        ServiceLocation loc = order.getLocationId() != null ? serviceLocationMapper.selectById(order.getLocationId()) : null;

        ServiceTask existingTask = taskMapper.selectOne(new LambdaQueryWrapper<ServiceTask>()
                .eq(ServiceTask::getSourceType, "HOME_ORDER")
                .eq(ServiceTask::getSourceId, orderId)
                .last("LIMIT 1"));

        RecommendRequest req = new RecommendRequest();
        req.setScheduledDate(order.getScheduledDate() != null ? order.getScheduledDate() : LocalDate.now());
        req.setStartTime(order.getStartTime() != null ? order.getStartTime() : LocalTime.of(9, 0));
        req.setEndTime(order.getEndTime() != null ? order.getEndTime() : LocalTime.of(12, 0));
        if (loc != null) {
            req.setLatitude(loc.getLatitude());
            req.setLongitude(loc.getLongitude());
        }
        String kw = (svc != null ? svc.getServiceName() : "") + " " +
                (order.getSpecialRequirements() != null ? order.getSpecialRequirements() : "");
        req.setKeywords(kw.trim());
        req.setCustomerId(order.getCustomerId());
        int staff = order.getRequiredStaff() != null && order.getRequiredStaff() > 0
                ? order.getRequiredStaff()
                : (svc != null && svc.getRequiredStaff() != null ? svc.getRequiredStaff() : 1);
        req.setRequiredStaff(staff);
        req.setIgnoreTaskId(existingTask != null ? existingTask.getId() : null);
        req.setContextLabel(order.getOrderNo() + (svc != null ? " · " + svc.getServiceName() : ""));
        return recommend(req);
    }

    public Map<String, Object> recommendForTask(Long taskId) {
        ServiceTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在: " + taskId);
        }
        RecommendRequest req = new RecommendRequest();
        req.setScheduledDate(task.getScheduledDate() != null ? task.getScheduledDate() : LocalDate.now());
        req.setStartTime(task.getStartTime() != null ? task.getStartTime() : LocalTime.of(9, 0));
        req.setEndTime(task.getEndTime() != null ? task.getEndTime() : LocalTime.of(12, 0));
        req.setLatitude(task.getLatitude());
        req.setLongitude(task.getLongitude());
        req.setKeywords(task.getTitle());
        req.setCustomerId(task.getCustomerId());
        req.setRequiredStaff("HOME_ORDER".equals(task.getSourceType()) ? 2 : 1);
        req.setIgnoreTaskId(task.getId());
        req.setContextLabel(task.getTaskNo() + " · " + task.getTitle());
        return recommend(req);
    }

    public Map<String, Object> recommend(RecommendRequest req) {
        LocalDate targetDate = req.getScheduledDate() != null ? req.getScheduledDate() : LocalDate.now();
        LocalTime startTime = req.getStartTime() != null ? req.getStartTime() : LocalTime.of(9, 0);
        LocalTime endTime = req.getEndTime() != null ? req.getEndTime() : LocalTime.of(12, 0);
        int requiredStaff = req.getRequiredStaff() != null && req.getRequiredStaff() > 0 ? req.getRequiredStaff() : 1;

        List<Employee> employees = employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .ne(Employee::getEmploymentStatus, "RESIGNED")
                .orderByAsc(Employee::getId));

        // Preload tenant-scoped signals in bulk to avoid N+1 queries
        List<WorkSchedule> daySchedules = scheduleMapper.selectList(new LambdaQueryWrapper<WorkSchedule>()
                .eq(WorkSchedule::getScheduleDate, targetDate)
                .eq(WorkSchedule::getStatus, "ACTIVE"));
        Map<Long, List<WorkSchedule>> schedulesByEmp = daySchedules.stream()
                .collect(Collectors.groupingBy(WorkSchedule::getEmployeeId));

        List<LeaveRecord> dayLeaves = leaveMapper.selectList(new LambdaQueryWrapper<LeaveRecord>()
                .eq(LeaveRecord::getLeaveDate, targetDate)
                .eq(LeaveRecord::getApprovalStatus, "APPROVED"));
        Map<Long, List<LeaveRecord>> leavesByEmp = dayLeaves.stream()
                .collect(Collectors.groupingBy(LeaveRecord::getEmployeeId));

        List<ServiceTask> allTasks = taskMapper.selectList(null);
        Map<Long, ServiceTask> taskById = allTasks.stream().collect(Collectors.toMap(ServiceTask::getId, t -> t, (a, b) -> a));

        List<TaskAssignment> allAssignments = assignmentMapper.selectList(null);
        Map<Long, List<TaskAssignment>> assignmentsByEmp = allAssignments.stream()
                .collect(Collectors.groupingBy(TaskAssignment::getEmployeeId));

        List<AttendanceRecord> recentAttendances = attendanceMapper.selectList(new LambdaQueryWrapper<AttendanceRecord>()
                .isNotNull(AttendanceRecord::getCheckInLat)
                .isNotNull(AttendanceRecord::getCheckInLng)
                .orderByDesc(AttendanceRecord::getId));
        Map<Long, AttendanceRecord> latestGpsByEmp = new HashMap<>();
        for (AttendanceRecord ar : recentAttendances) {
            latestGpsByEmp.putIfAbsent(ar.getEmployeeId(), ar);
        }

        List<CustomerComplaint> complaints = complaintMapper.selectList(null);
        Map<Long, Long> complaintCountByEmp = complaints.stream()
                .filter(c -> c.getResponsibleEmployeeId() != null)
                .collect(Collectors.groupingBy(CustomerComplaint::getResponsibleEmployeeId, Collectors.counting()));

        List<String> targetTokens = extractTokens(req.getKeywords());

        List<Map<String, Object>> candidates = new ArrayList<>();
        for (Employee emp : employees) {
            List<WorkSchedule> empScheds = schedulesByEmp.getOrDefault(emp.getId(), List.of());
            List<LeaveRecord> empLeaves = leavesByEmp.getOrDefault(emp.getId(), List.of());
            List<TaskAssignment> empAssigns = assignmentsByEmp.getOrDefault(emp.getId(), List.of());

            // 1. Hard availability & conflict check
            boolean eligible = true;
            String conflictReason = null;

            if ("ON_LEAVE".equalsIgnoreCase(emp.getEmploymentStatus())) {
                eligible = false;
                conflictReason = "员工当前处于休假状态";
            }
            if (eligible) {
                for (LeaveRecord lr : empLeaves) {
                    if (timesOverlap(startTime, endTime,
                            lr.getStartTime() != null ? lr.getStartTime() : LocalTime.MIN,
                            lr.getEndTime() != null ? lr.getEndTime() : LocalTime.MAX)) {
                        eligible = false;
                        conflictReason = "当日已审批请假（" + lr.getLeaveType() + "）";
                        break;
                    }
                }
            }
            if (eligible) {
                for (WorkSchedule ws : empScheds) {
                    if (req.getIgnoreTaskId() != null && req.getIgnoreTaskId().equals(ws.getRefId())) {
                        continue;
                    }
                    if (timesOverlap(startTime, endTime, ws.getStartTime(), ws.getEndTime())) {
                        eligible = false;
                        conflictReason = String.format("时段冲突：%s (%s-%s)",
                                ws.getTitle() != null ? ws.getTitle() : ws.getScheduleType(),
                                String.valueOf(ws.getStartTime()).substring(0, 5),
                                String.valueOf(ws.getEndTime()).substring(0, 5));
                        break;
                    }
                }
            }

            // 2. Skill Match Score (0..100, weight 30%)
            String empSkillText = ((emp.getSkillsCsv() != null ? emp.getSkillsCsv() : "") + " " +
                    (emp.getJobTitle() != null ? emp.getJobTitle() : "") + " " +
                    (emp.getCertifications() != null ? emp.getCertifications() : "")).toLowerCase();
            List<String> matchedSkills = new ArrayList<>();
            for (String tok : targetTokens) {
                if (empSkillText.contains(tok.toLowerCase())) {
                    matchedSkills.add(tok);
                }
            }
            int skillScore;
            if (targetTokens.isEmpty()) {
                skillScore = StringUtils.hasText(emp.getSkillsCsv()) ? 82 : 70;
            } else if (!matchedSkills.isEmpty()) {
                skillScore = Math.min(100, 72 + (int) Math.round(28.0 * matchedSkills.size() / targetTokens.size()));
            } else {
                skillScore = StringUtils.hasText(emp.getSkillsCsv()) ? 62 : 55;
            }

            // 3. Distance / Proximity Score (0..100, weight 25%)
            Double distanceKm = null;
            int distanceScore = 72;
            if (req.getLatitude() != null && req.getLongitude() != null) {
                double[] anchor = findSpatialAnchor(emp.getId(), targetDate, empAssigns, taskById, latestGpsByEmp.get(emp.getId()));
                if (anchor != null) {
                    double meters = GeoUtils.distanceMeters(
                            req.getLatitude().doubleValue(), req.getLongitude().doubleValue(),
                            anchor[0], anchor[1]);
                    distanceKm = Math.round(meters / 10.0) / 100.0; // 2 decimal km
                    if (distanceKm <= 1.0) distanceScore = 100;
                    else if (distanceKm <= 3.0) distanceScore = 92;
                    else if (distanceKm <= 5.0) distanceScore = 84;
                    else if (distanceKm <= 10.0) distanceScore = 72;
                    else if (distanceKm <= 20.0) distanceScore = 58;
                    else distanceScore = 42;
                }
            }

            // 4. Daily Workload Balance Score (0..100, weight 20%)
            int sameDayTasks = (int) empScheds.stream()
                    .filter(ws -> req.getIgnoreTaskId() == null || !req.getIgnoreTaskId().equals(ws.getRefId()))
                    .count();
            int workloadScore = switch (sameDayTasks) {
                case 0 -> 100;
                case 1 -> 82;
                case 2 -> 60;
                default -> 35;
            };

            // 5. Historical Quality & Repeat-Customer Score (0..100, weight 25%)
            long completedTasks = empAssigns.stream()
                    .map(a -> taskById.get(a.getTaskId()))
                    .filter(t -> t != null && "COMPLETED".equals(t.getTaskStatus()))
                    .count();
            long empComplaints = complaintCountByEmp.getOrDefault(emp.getId(), 0L);
            boolean servedCustomerBefore = req.getCustomerId() != null && empAssigns.stream()
                    .map(a -> taskById.get(a.getTaskId()))
                    .anyMatch(t -> t != null && req.getCustomerId().equals(t.getCustomerId()));

            int qualityScore = 84 + (int) Math.min(10, completedTasks * 3) - (int) (empComplaints * 16);
            if (servedCustomerBefore) {
                qualityScore += 8;
            }
            qualityScore = Math.max(20, Math.min(100, qualityScore));

            int totalScore = (int) Math.round(
                    skillScore * 0.30 + distanceScore * 0.25 + workloadScore * 0.20 + qualityScore * 0.25);

            List<String> reasons = new ArrayList<>();
            if (!eligible) {
                reasons.add(conflictReason);
            } else {
                if (!matchedSkills.isEmpty()) {
                    reasons.add("技能匹配(" + String.join("/", matchedSkills.subList(0, Math.min(2, matchedSkills.size()))) + ")");
                }
                if (distanceKm != null) {
                    reasons.add(distanceKm <= 3.0 ? String.format("就近派单 %.1f km", distanceKm) : String.format("距参考点 %.1f km", distanceKm));
                }
                if (sameDayTasks == 0) {
                    reasons.add("当日空闲负载优");
                } else {
                    reasons.add("当日已有 " + sameDayTasks + " 项排班");
                }
                if (servedCustomerBefore) {
                    reasons.add("历史熟客优先");
                }
                if (empComplaints == 0) {
                    reasons.add("零投诉口碑稳");
                } else {
                    reasons.add("历史投诉 " + empComplaints + " 次");
                }
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("employeeId", emp.getId());
            row.put("fullName", emp.getFullName());
            row.put("phone", emp.getPhone());
            row.put("jobTitle", emp.getJobTitle());
            row.put("skillsCsv", emp.getSkillsCsv());
            row.put("hourlyRate", emp.getHourlyRate());
            row.put("eligible", eligible);
            row.put("conflictReason", conflictReason);
            row.put("totalScore", totalScore);
            row.put("breakdown", Map.of(
                    "skillScore", skillScore,
                    "distanceScore", distanceScore,
                    "workloadScore", workloadScore,
                    "qualityScore", qualityScore
            ));
            row.put("distanceKm", distanceKm);
            row.put("sameDayTasks", sameDayTasks);
            row.put("completedTasks", completedTasks);
            row.put("complaintCount", empComplaints);
            row.put("servedCustomerBefore", servedCustomerBefore);
            row.put("reasons", reasons);
            candidates.add(row);
        }

        // Sort: eligible first, then by totalScore descending, then employeeId ascending
        candidates.sort((a, b) -> {
            boolean ea = Boolean.TRUE.equals(a.get("eligible"));
            boolean eb = Boolean.TRUE.equals(b.get("eligible"));
            if (ea != eb) return ea ? -1 : 1;
            int cmp = Integer.compare((Integer) b.get("totalScore"), (Integer) a.get("totalScore"));
            if (cmp != 0) return cmp;
            return Long.compare((Long) a.get("employeeId"), (Long) b.get("employeeId"));
        });

        int rank = 1;
        for (Map<String, Object> c : candidates) {
            c.put("rank", rank++);
        }

        // Build one-click recommended team
        List<String> areaTemplates = requiredStaff >= 2
                ? List.of("厨房与卫生间", "客厅与卧室", "玻璃与阳台", "全屋收尾复检")
                : List.of("全区域清洁");
        List<Map<String, Object>> recommendedTeam = new ArrayList<>();
        List<Map<String, Object>> eligibleList = candidates.stream()
                .filter(c -> Boolean.TRUE.equals(c.get("eligible")))
                .toList();
        for (int i = 0; i < Math.min(requiredStaff, eligibleList.size()); i++) {
            Map<String, Object> c = eligibleList.get(i);
            Map<String, Object> member = new LinkedHashMap<>();
            member.put("employeeId", c.get("employeeId"));
            member.put("fullName", c.get("fullName"));
            member.put("totalScore", c.get("totalScore"));
            member.put("assignedArea", areaTemplates.get(i % areaTemplates.size()));
            member.put("isLeader", i == 0);
            recommendedTeam.add(member);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("contextLabel", req.getContextLabel());
        result.put("scheduledDate", targetDate);
        result.put("startTime", startTime);
        result.put("endTime", endTime);
        result.put("requiredStaff", requiredStaff);
        result.put("eligibleCount", eligibleList.size());
        result.put("totalEvaluated", candidates.size());
        result.put("weights", Map.of("skill", 30, "distance", 25, "workload", 20, "quality", 25));
        result.put("recommendedTeam", recommendedTeam);
        result.put("candidates", candidates);
        return result;
    }

    private double[] findSpatialAnchor(Long empId,
                                       LocalDate targetDate,
                                       List<TaskAssignment> empAssigns,
                                       Map<Long, ServiceTask> taskById,
                                       AttendanceRecord latestAttendance) {
        // Prefer same-day task coordinates
        for (TaskAssignment a : empAssigns) {
            ServiceTask t = taskById.get(a.getTaskId());
            if (t != null && targetDate.equals(t.getScheduledDate())
                    && t.getLatitude() != null && t.getLongitude() != null) {
                return new double[]{t.getLatitude().doubleValue(), t.getLongitude().doubleValue()};
            }
        }
        // Fall back to latest GPS attendance check-in
        if (latestAttendance != null && latestAttendance.getCheckInLat() != null && latestAttendance.getCheckInLng() != null) {
            return new double[]{latestAttendance.getCheckInLat().doubleValue(), latestAttendance.getCheckInLng().doubleValue()};
        }
        return null;
    }

    private List<String> extractTokens(String raw) {
        if (!StringUtils.hasText(raw)) return List.of();
        Set<String> found = new LinkedHashSet<>();
        for (String kw : DOMAIN_KEYWORDS) {
            if (raw.contains(kw)) {
                found.add(kw);
            }
        }
        return new ArrayList<>(found);
    }

    private boolean timesOverlap(LocalTime s1, LocalTime e1, LocalTime s2, LocalTime e2) {
        if (s1 == null || e1 == null || s2 == null || e2 == null) return false;
        return s1.isBefore(e2) && s2.isBefore(e1);
    }
}
