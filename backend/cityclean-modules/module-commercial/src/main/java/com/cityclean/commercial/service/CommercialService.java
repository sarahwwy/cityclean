package com.cityclean.commercial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.commercial.entity.*;
import com.cityclean.commercial.mapper.*;
import com.cityclean.common.enums.TaskSourceType;
import com.cityclean.common.enums.TaskStatus;
import com.cityclean.common.event.TaskStatusChangedEvent;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.mapper.AttendanceRecordMapper;
import com.cityclean.task.mapper.ServiceTaskMapper;
import com.cityclean.task.service.UnifiedTaskService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import com.cityclean.resource.service.ResourceService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommercialService {

    private final ServiceContractMapper contractMapper;
    private final CleaningProjectMapper projectMapper;
    private final ProjectSiteMapper siteMapper;
    private final ServicePlanMapper planMapper;
    private final InspectionRecordMapper inspectionMapper;
    private final RectificationMapper rectificationMapper;
    private final CustomerService customerService;
    private final UnifiedTaskService taskService;
    private final ServiceTaskMapper taskMapper;
    private final AttendanceRecordMapper attendanceMapper;
    private final EmployeeMapper employeeMapper;
    private final ResourceService resourceService;
    private final ObjectMapper objectMapper;
    private final AuditLogService auditLogService;

    public List<Map<String, Object>> listContracts() {
        List<ServiceContract> list = contractMapper.selectList(
                new LambdaQueryWrapper<ServiceContract>().orderByDesc(ServiceContract::getId));
        Map<Long, Customer> custMap = customerService.listCustomers("ENTERPRISE", null)
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));
        List<Map<String, Object>> out = new ArrayList<>();
        for (ServiceContract c : list) {
            Customer cust = custMap.get(c.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("contractNo", c.getContractNo());
            m.put("customerId", c.getCustomerId());
            m.put("customerName", cust != null ? cust.getCustomerName() : "");
            m.put("contractName", c.getContractName());
            m.put("totalAmount", c.getTotalAmount());
            m.put("monthlyAmount", c.getMonthlyAmount());
            m.put("billingCycle", c.getBillingCycle());
            m.put("startDate", c.getStartDate());
            m.put("endDate", c.getEndDate());
            m.put("serviceStandard", c.getServiceStandard());
            m.put("headcount", c.getHeadcount());
            m.put("status", c.getStatus());
            out.add(m);
        }
        return out;
    }

    public ServiceContract createContract(ServiceContract req) {
        customerService.getCustomer(req.getCustomerId());
        if (!StringUtils.hasText(req.getContractNo())) {
            req.setContractNo("CT-" + LocalDate.now().getYear() + "-" + (1000 + new Random().nextInt(9000)));
        }
        if (!StringUtils.hasText(req.getBillingCycle())) req.setBillingCycle("MONTHLY");
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("ACTIVE");
        if (req.getHeadcount() == null) req.setHeadcount(2);
        contractMapper.insert(req);
        auditLogService.record("COMMERCIAL", "CREATE_CONTRACT", "CONTRACT", req.getId(), "新建商业合同 " + req.getContractName());
        return req;
    }

    public List<Map<String, Object>> listProjects(Long contractId) {
        LambdaQueryWrapper<CleaningProject> qw = new LambdaQueryWrapper<>();
        if (contractId != null) qw.eq(CleaningProject::getContractId, contractId);
        List<CleaningProject> projects = projectMapper.selectList(qw.orderByDesc(CleaningProject::getId));

        Map<Long, ServiceContract> contractMap = contractMapper.selectList(null)
                .stream().collect(Collectors.toMap(ServiceContract::getId, c -> c));
        Map<Long, Customer> custMap = customerService.listCustomers(null, null)
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));

        List<Map<String, Object>> out = new ArrayList<>();
        for (CleaningProject p : projects) {
            ServiceContract ct = contractMap.get(p.getContractId());
            Customer cust = custMap.get(p.getCustomerId());
            long siteCount = siteMapper.selectCount(new LambdaQueryWrapper<ProjectSite>().eq(ProjectSite::getProjectId, p.getId()));
            long planCount = planMapper.selectCount(new LambdaQueryWrapper<ServicePlan>().eq(ServicePlan::getProjectId, p.getId()));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("projectCode", p.getProjectCode());
            m.put("projectName", p.getProjectName());
            m.put("contractId", p.getContractId());
            m.put("contractName", ct != null ? ct.getContractName() : "");
            m.put("customerId", p.getCustomerId());
            m.put("customerName", cust != null ? cust.getCustomerName() : "");
            m.put("monthlyBudget", p.getMonthlyBudget());
            m.put("headcount", p.getHeadcount());
            m.put("siteCount", siteCount);
            m.put("planCount", planCount);
            m.put("status", p.getStatus());
            out.add(m);
        }
        return out;
    }

    public CleaningProject createProject(CleaningProject req) {
        ServiceContract contract = contractMapper.selectById(req.getContractId());
        if (contract == null) throw new BizException(ErrorCode.NOT_FOUND, "关联商业合同不存在");
        req.setCustomerId(contract.getCustomerId());
        if (!StringUtils.hasText(req.getProjectCode())) {
            req.setProjectCode("PRJ-" + (1000 + new Random().nextInt(9000)));
        }
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("ACTIVE");
        if (req.getMonthlyBudget() == null) req.setMonthlyBudget(contract.getMonthlyAmount());
        if (req.getHeadcount() == null) req.setHeadcount(contract.getHeadcount());
        projectMapper.insert(req);
        return req;
    }

    public List<ProjectSite> listSites(Long projectId) {
        LambdaQueryWrapper<ProjectSite> qw = new LambdaQueryWrapper<>();
        if (projectId != null) qw.eq(ProjectSite::getProjectId, projectId);
        return siteMapper.selectList(qw.orderByAsc(ProjectSite::getId));
    }

    public ProjectSite createSite(ProjectSite req) {
        if (projectMapper.selectById(req.getProjectId()) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商业项目不存在");
        }
        if (req.getGeofenceRadiusMeters() == null) req.setGeofenceRadiusMeters(200);
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("ACTIVE");
        siteMapper.insert(req);
        return req;
    }

    public List<ServicePlan> listPlans(Long projectId) {
        LambdaQueryWrapper<ServicePlan> qw = new LambdaQueryWrapper<>();
        if (projectId != null) qw.eq(ServicePlan::getProjectId, projectId);
        return planMapper.selectList(qw.orderByAsc(ServicePlan::getId));
    }

    public ServicePlan createPlan(ServicePlan req) {
        if (projectMapper.selectById(req.getProjectId()) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商业项目不存在");
        }
        if (siteMapper.selectById(req.getSiteId()) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "服务站点不存在");
        }
        if (!StringUtils.hasText(req.getFrequency())) req.setFrequency("DAILY");
        if (req.getEnabled() == null) req.setEnabled(1);
        planMapper.insert(req);
        return req;
    }

    /**
     * Generates upcoming recurring tasks idempotently for a single plan (or all enabled plans in current tenant).
     */
    public Map<String, Object> generateTasksForRange(Long planId, LocalDate startDate, int days) {
        LocalDate from = startDate != null ? startDate : LocalDate.now();
        int span = Math.max(1, Math.min(days, 14));

        List<ServicePlan> plans;
        if (planId != null) {
            ServicePlan p = planMapper.selectById(planId);
            if (p == null) throw new BizException(ErrorCode.NOT_FOUND, "服务计划不存在");
            plans = List.of(p);
        } else {
            plans = planMapper.selectList(new LambdaQueryWrapper<ServicePlan>().eq(ServicePlan::getEnabled, 1));
        }

        int createdOrVerified = 0;
        List<Long> taskIds = new ArrayList<>();
        for (ServicePlan plan : plans) {
            CleaningProject project = projectMapper.selectById(plan.getProjectId());
            ProjectSite site = siteMapper.selectById(plan.getSiteId());
            if (project == null || site == null || !"ACTIVE".equals(project.getStatus())) continue;

            for (int d = 0; d < span; d++) {
                LocalDate date = from.plusDays(d);
                if (!matchesFrequency(plan, date)) continue;

                String slotKey = "plan:" + plan.getId() + ":" + date + ":" + plan.getStartTime();
                ServiceTask existing = taskMapper.selectOne(new LambdaQueryWrapper<ServiceTask>()
                        .eq(ServiceTask::getPlanSlotKey, slotKey));
                if (existing != null) {
                    taskIds.add(existing.getId());
                    continue;
                }

                UnifiedTaskService.CreateTaskCmd cmd = new UnifiedTaskService.CreateTaskCmd();
                cmd.setSourceType(TaskSourceType.COMMERCIAL_PLAN);
                cmd.setSourceId(plan.getId());
                cmd.setTitle(project.getProjectName() + " · " + plan.getPlanName());
                cmd.setCustomerId(project.getCustomerId());
                cmd.setProjectId(project.getId());
                cmd.setSiteId(site.getId());
                cmd.setAddress(site.getAddress() + " (" + site.getSiteName() + ")");
                cmd.setLatitude(site.getLatitude());
                cmd.setLongitude(site.getLongitude());
                cmd.setGeofenceRadiusMeters(site.getGeofenceRadiusMeters());
                cmd.setScheduledDate(date);
                cmd.setStartTime(plan.getStartTime());
                cmd.setEndTime(plan.getEndTime());
                cmd.setPlanSlotKey(slotKey);
                cmd.setDeptId(project.getDeptId());
                cmd.setTeamId(plan.getDefaultTeamId() != null ? plan.getDefaultTeamId() : project.getTeamId());
                cmd.setSupervisorEmployeeId(project.getSupervisorEmployeeId());
                cmd.setChecklistItems(parseChecklist(plan.getChecklistJson(), plan.getAreaName(), plan.getServiceContent()));

                ServiceTask created = taskService.createTask(cmd);
                // Best-effort auto-assign default employees (ignore schedule conflict so batch generation never fails)
                if (StringUtils.hasText(plan.getDefaultEmployeeIdsCsv())) {
                    List<UnifiedTaskService.AssignmentInput> inputs = new ArrayList<>();
                    for (String part : plan.getDefaultEmployeeIdsCsv().split(",")) {
                        if (!part.trim().isEmpty()) {
                            UnifiedTaskService.AssignmentInput ai = new UnifiedTaskService.AssignmentInput();
                            ai.setEmployeeId(Long.valueOf(part.trim()));
                            ai.setAssignedArea(plan.getAreaName());
                            ai.setIsLeader(inputs.isEmpty());
                            inputs.add(ai);
                        }
                    }
                    if (!inputs.isEmpty()) {
                        try {
                            taskService.assignEmployees(created.getId(), inputs);
                        } catch (Exception ex) {
                            log.info("Auto-assign skipped for generated task {} due to: {}", created.getId(), ex.getMessage());
                        }
                    }
                }
                taskIds.add(created.getId());
                createdOrVerified++;
            }
        }
        return Map.of(
                "generatedCount", createdOrVerified,
                "taskIds", taskIds
        );
    }

    private boolean matchesFrequency(ServicePlan plan, LocalDate date) {
        return switch (plan.getFrequency()) {
            case "DAILY" -> true;
            case "WEEKLY" -> {
                if (!StringUtils.hasText(plan.getWeekDaysCsv())) yield date.getDayOfWeek().getValue() <= 5;
                String dow = String.valueOf(date.getDayOfWeek().getValue());
                yield Arrays.stream(plan.getWeekDaysCsv().split(",")).map(String::trim).anyMatch(dow::equals);
            }
            case "MONTHLY" -> plan.getMonthDay() != null && date.getDayOfMonth() == plan.getMonthDay();
            default -> true;
        };
    }

    /**
     * Supervisor site inspection. If score < 80 or passed == false, automatically spawns a Rectification + Unified Task!
     */
    @Transactional
    public Map<String, Object> createInspection(CreateInspectionReq req) {
        CleaningProject project = projectMapper.selectById(req.getProjectId());
        if (project == null) throw new BizException(ErrorCode.NOT_FOUND, "项目不存在");
        ProjectSite site = siteMapper.selectById(req.getSiteId());
        if (site == null) throw new BizException(ErrorCode.NOT_FOUND, "服务站点不存在");

        LoginUser user = SecurityContextHelper.getCurrentUser();
        boolean passed = req.getPassed() != null ? req.getPassed() : (req.getScore() != null && req.getScore() >= 80);

        InspectionRecord rec = new InspectionRecord();
        rec.setProjectId(project.getId());
        rec.setSiteId(site.getId());
        rec.setTaskId(req.getTaskId());
        rec.setInspectorEmployeeId(user.getEmployeeId());
        rec.setInspectorName(user.getRealName());
        rec.setScore(req.getScore() != null ? req.getScore() : (passed ? 95 : 65));
        rec.setPassed(passed ? 1 : 0);
        rec.setIssuesFound(req.getIssuesFound());
        try {
            rec.setPhotoUrlsJson(req.getPhotoUrls() != null ? objectMapper.writeValueAsString(req.getPhotoUrls()) : "[]");
        } catch (Exception e) {
            rec.setPhotoUrlsJson("[]");
        }
        rec.setInspectedAt(LocalDateTime.now());
        inspectionMapper.insert(rec);

        Rectification rect = null;
        if (!passed) {
            rect = new Rectification();
            rect.setInspectionId(rec.getId());
            rect.setProjectId(project.getId());
            rect.setSiteId(site.getId());
            rect.setAssigneeEmployeeId(req.getAssigneeEmployeeId());
            rect.setIssueDescription(StringUtils.hasText(req.getIssuesFound()) ? req.getIssuesFound() : "巡检评分不达标，请立即整改");
            rect.setDueAt(LocalDateTime.now().plusHours(req.getRectifyHours() != null ? req.getRectifyHours() : 24));
            rect.setStatus("OPEN");
            rectificationMapper.insert(rect);

            // Create a QUALITY_RECTIFICATION task in Unified Task Center
            UnifiedTaskService.CreateTaskCmd cmd = new UnifiedTaskService.CreateTaskCmd();
            cmd.setSourceType(TaskSourceType.QUALITY_RECTIFICATION);
            cmd.setSourceId(rect.getId());
            cmd.setTitle("【质量整改】" + project.getProjectName() + " - " + site.getSiteName());
            cmd.setCustomerId(project.getCustomerId());
            cmd.setProjectId(project.getId());
            cmd.setSiteId(site.getId());
            cmd.setAddress(site.getAddress());
            cmd.setLatitude(site.getLatitude());
            cmd.setLongitude(site.getLongitude());
            cmd.setGeofenceRadiusMeters(site.getGeofenceRadiusMeters());
            cmd.setScheduledDate(LocalDate.now());
            cmd.setStartTime(LocalTime.of(14, 0));
            cmd.setEndTime(LocalTime.of(16, 0));
            cmd.setDeptId(project.getDeptId());
            cmd.setTeamId(project.getTeamId());
            cmd.setChecklistItems(List.of(
                    new UnifiedTaskService.ChecklistSeed("整改项", rect.getIssueDescription()),
                    new UnifiedTaskService.ChecklistSeed("整改留痕", "拍摄整改后对比照片并提交复检")
            ));
            if (req.getAssigneeEmployeeId() != null) {
                UnifiedTaskService.AssignmentInput ai = new UnifiedTaskService.AssignmentInput();
                ai.setEmployeeId(req.getAssigneeEmployeeId());
                ai.setAssignedArea("质量整改");
                ai.setIsLeader(true);
                cmd.setInitialAssignments(List.of(ai));
            }
            ServiceTask rectTask = taskService.createTask(cmd);
            rect.setRectificationTaskId(rectTask.getId());
            rectificationMapper.updateById(rect);
        }

        auditLogService.record("QUALITY", "INSPECTION", "PROJECT", project.getId(),
                "项目巡检评分 " + rec.getScore() + " (" + (passed ? "合格" : "不合格-已建整改任务") + ")");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("inspection", rec);
        result.put("rectification", rect);
        return result;
    }

    public List<InspectionRecord> listInspections(Long projectId) {
        LambdaQueryWrapper<InspectionRecord> qw = new LambdaQueryWrapper<>();
        if (projectId != null) qw.eq(InspectionRecord::getProjectId, projectId);
        return inspectionMapper.selectList(qw.orderByDesc(InspectionRecord::getInspectedAt));
    }

    public List<Rectification> listRectifications(Long projectId, String status) {
        LambdaQueryWrapper<Rectification> qw = new LambdaQueryWrapper<>();
        if (projectId != null) qw.eq(Rectification::getProjectId, projectId);
        if (StringUtils.hasText(status)) qw.eq(Rectification::getStatus, status);
        return rectificationMapper.selectList(qw.orderByDesc(Rectification::getId));
    }

    @Transactional
    public Rectification recheckRectification(Long id, boolean passed, String comment) {
        Rectification rect = rectificationMapper.selectById(id);
        if (rect == null) throw new BizException(ErrorCode.NOT_FOUND, "整改单不存在");
        rect.setStatus(passed ? "CLOSED" : "OPEN");
        rect.setRecheckComment(comment);
        rect.setRecheckedAt(LocalDateTime.now());
        rectificationMapper.updateById(rect);

        if (rect.getRectificationTaskId() != null) {
            taskService.supervisorReview(rect.getRectificationTaskId(), passed, comment);
        }
        return rect;
    }

    @EventListener
    public void onRectificationTaskChanged(TaskStatusChangedEvent event) {
        if (event.getSourceType() != TaskSourceType.QUALITY_RECTIFICATION) return;
        Rectification rect = rectificationMapper.selectById(event.getSourceId());
        if (rect == null) return;
        if (event.getNewStatus() == TaskStatus.SUBMITTED) {
            rect.setStatus("SUBMITTED");
            rectificationMapper.updateById(rect);
        }
    }

    /**
     * Monthly project operational & gross margin preview (revenue vs attendance labor cost).
     */
    public Map<String, Object> getProjectMonthlySummary(Long projectId) {
        CleaningProject project = projectMapper.selectById(projectId);
        if (project == null) throw new BizException(ErrorCode.NOT_FOUND, "项目不存在");
        ServiceContract contract = contractMapper.selectById(project.getContractId());

        List<ServiceTask> tasks = taskMapper.selectList(
                new LambdaQueryWrapper<ServiceTask>().eq(ServiceTask::getProjectId, projectId));
        long completedTasks = tasks.stream().filter(t -> "COMPLETED".equals(t.getTaskStatus())).count();
        double completionRate = tasks.isEmpty() ? 100.0 : Math.round(completedTasks * 1000.0 / tasks.size()) / 10.0;

        List<InspectionRecord> inspections = listInspections(projectId);
        double avgScore = inspections.isEmpty() ? 100.0 :
                Math.round(inspections.stream().mapToInt(InspectionRecord::getScore).average().orElse(100.0) * 10.0) / 10.0;

        List<AttendanceRecord> atts = attendanceMapper.selectList(
                new LambdaQueryWrapper<AttendanceRecord>().eq(AttendanceRecord::getProjectId, projectId));
        Map<Long, Employee> empMap = employeeMapper.selectList(null)
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));

        int totalMinutes = 0;
        BigDecimal laborCost = BigDecimal.ZERO;
        for (AttendanceRecord a : atts) {
            int mins = a.getWorkMinutes() != null ? a.getWorkMinutes() : 0;
            totalMinutes += mins;
            Employee emp = empMap.get(a.getEmployeeId());
            BigDecimal rate = emp != null && emp.getHourlyRate() != null ? emp.getHourlyRate() : new BigDecimal("45.00");
            laborCost = laborCost.add(rate.multiply(BigDecimal.valueOf(mins / 60.0))).setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal monthlyRevenue = contract != null && contract.getMonthlyAmount() != null
                ? contract.getMonthlyAmount() : project.getMonthlyBudget();
        YearMonth currentYm = YearMonth.now();
        BigDecimal materialCost = resourceService.sumMaterialCostForProject(projectId, currentYm);
        BigDecimal otherExpense = resourceService.sumOtherExpenseForProject(projectId, currentYm);
        BigDecimal grossProfit = monthlyRevenue.subtract(laborCost).subtract(materialCost).subtract(otherExpense);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("projectId", projectId);
        out.put("projectName", project.getProjectName());
        out.put("monthlyRevenue", monthlyRevenue);
        out.put("laborCost", laborCost);
        out.put("materialCost", materialCost);
        out.put("otherExpense", otherExpense);
        out.put("estimatedMaterialCost", materialCost);
        out.put("grossProfit", grossProfit);
        out.put("totalTasks", tasks.size());
        out.put("completedTasks", completedTasks);
        out.put("completionRate", completionRate);
        out.put("totalWorkHours", Math.round(totalMinutes / 6.0) / 10.0);
        out.put("avgQualityScore", avgScore);
        out.put("inspectionCount", inspections.size());
        return out;
    }

    private List<UnifiedTaskService.ChecklistSeed> parseChecklist(String json, String areaName, String content) {
        if (StringUtils.hasText(json)) {
            try {
                return objectMapper.readValue(json, new TypeReference<>() {});
            } catch (Exception ignored) {
            }
        }
        return List.of(
                new UnifiedTaskService.ChecklistSeed(areaName, content),
                new UnifiedTaskService.ChecklistSeed(areaName, "垃圾清运与现场消杀拍照留存")
        );
    }

    @Data
    public static class CreateInspectionReq {
        private Long projectId;
        private Long siteId;
        private Long taskId;
        private Integer score;
        private Boolean passed;
        private String issuesFound;
        private List<String> photoUrls;
        private Long assigneeEmployeeId;
        private Integer rectifyHours;
    }
}
