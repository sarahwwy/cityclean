package com.cityclean.analytics.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.analytics.entity.AiInsightReport;
import com.cityclean.analytics.mapper.AiInsightReportMapper;
import com.cityclean.commercial.entity.*;
import com.cityclean.commercial.mapper.*;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.mapper.CustomerMapper;
import com.cityclean.home.entity.HomeOrder;
import com.cityclean.home.entity.PaymentRecord;
import com.cityclean.home.entity.SalaryRecord;
import com.cityclean.home.mapper.HomeOrderMapper;
import com.cityclean.home.mapper.PaymentRecordMapper;
import com.cityclean.home.mapper.SalaryRecordMapper;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.resource.entity.InventoryItem;
import com.cityclean.resource.mapper.InventoryItemMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.entity.TaskAssignment;
import com.cityclean.task.mapper.AttendanceRecordMapper;
import com.cityclean.task.mapper.ServiceTaskMapper;
import com.cityclean.task.mapper.TaskAssignmentMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AI Business Analytics & Advisory Engine for CityClean SaaS tenants.
 * Aggregates multi-module operational data into health indices, project margin diagnostics,
 * workforce efficiency rankings, churn risk alerts, 30-day revenue forecasts, and interactive Q&A.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiBusinessAnalyticsService {

    private final CustomerMapper customerMapper;
    private final EmployeeMapper employeeMapper;
    private final HomeOrderMapper homeOrderMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final SalaryRecordMapper salaryRecordMapper;
    private final ServiceContractMapper contractMapper;
    private final CleaningProjectMapper projectMapper;
    private final CommercialMonthlyBillMapper billMapper;
    private final InspectionRecordMapper inspectionMapper;
    private final RectificationMapper rectificationMapper;
    private final CustomerComplaintMapper complaintMapper;
    private final ServiceTaskMapper taskMapper;
    private final TaskAssignmentMapper assignmentMapper;
    private final AttendanceRecordMapper attendanceMapper;
    private final InventoryItemMapper inventoryMapper;
    private final AiInsightReportMapper reportMapper;
    private final ObjectMapper objectMapper;

    @Value("${cityclean.ai.api-key:}")
    private String aiApiKey;

    @Value("${cityclean.ai.base-url:https://api.openai.com/v1}")
    private String aiBaseUrl;

    @Value("${cityclean.ai.model:gpt-4o-mini}")
    private String aiModel;

    public Map<String, Object> getExecutiveAnalytics() {
        List<Customer> customers = customerMapper.selectList(null);
        Map<Long, Customer> custById = customers.stream().collect(Collectors.toMap(Customer::getId, c -> c, (a, b) -> a));

        List<Employee> employees = employeeMapper.selectList(new LambdaQueryWrapper<Employee>()
                .ne(Employee::getEmploymentStatus, "RESIGNED"));
        List<HomeOrder> homeOrders = homeOrderMapper.selectList(null);
        List<PaymentRecord> payments = paymentRecordMapper.selectList(null);
        List<SalaryRecord> salaries = salaryRecordMapper.selectList(null);
        List<ServiceContract> contracts = contractMapper.selectList(null);
        Map<Long, ServiceContract> contractById = contracts.stream().collect(Collectors.toMap(ServiceContract::getId, c -> c, (a, b) -> a));

        List<CleaningProject> projects = projectMapper.selectList(null);
        List<CommercialMonthlyBill> bills = billMapper.selectList(new LambdaQueryWrapper<CommercialMonthlyBill>()
                .orderByDesc(CommercialMonthlyBill::getBillMonth)
                .orderByDesc(CommercialMonthlyBill::getId));
        List<InspectionRecord> inspections = inspectionMapper.selectList(null);
        List<Rectification> rectifications = rectificationMapper.selectList(null);
        List<CustomerComplaint> complaints = complaintMapper.selectList(null);
        List<ServiceTask> tasks = taskMapper.selectList(null);
        List<TaskAssignment> assignments = assignmentMapper.selectList(null);
        List<AttendanceRecord> attendances = attendanceMapper.selectList(null);
        List<InventoryItem> inventoryItems = inventoryMapper.selectList(null);

        // 1. Project profitability diagnostics
        Map<Long, CommercialMonthlyBill> latestBillByProject = new HashMap<>();
        for (CommercialMonthlyBill b : bills) {
            if (b.getProjectId() != null) {
                latestBillByProject.putIfAbsent(b.getProjectId(), b);
            }
        }
        Map<Long, List<InspectionRecord>> inspByProject = inspections.stream()
                .filter(i -> i.getProjectId() != null)
                .collect(Collectors.groupingBy(InspectionRecord::getProjectId));
        Map<Long, Long> complaintsByProject = complaints.stream()
                .filter(c -> "COMMERCIAL_PROJECT".equals(c.getBizType()) && c.getBizId() != null)
                .collect(Collectors.groupingBy(CustomerComplaint::getBizId, Collectors.counting()));

        List<Map<String, Object>> projectProfitability = new ArrayList<>();
        List<Double> marginSamples = new ArrayList<>();
        BigDecimal commercialMrr = BigDecimal.ZERO;

        for (CleaningProject p : projects) {
            ServiceContract contract = p.getContractId() != null ? contractById.get(p.getContractId()) : null;
            CommercialMonthlyBill latestBill = latestBillByProject.get(p.getId());

            BigDecimal rev = latestBill != null && latestBill.getContractRevenue() != null
                    ? latestBill.getContractRevenue()
                    : (contract != null && contract.getMonthlyAmount() != null ? contract.getMonthlyAmount() : BigDecimal.ZERO);
            if ("ACTIVE".equals(p.getStatus())) {
                commercialMrr = commercialMrr.add(rev);
            }

            BigDecimal labor = latestBill != null && latestBill.getLaborCost() != null
                    ? latestBill.getLaborCost()
                    : (p.getMonthlyBudget() != null ? p.getMonthlyBudget().multiply(new BigDecimal("0.72")) : BigDecimal.ZERO);
            BigDecimal material = latestBill != null && latestBill.getMaterialCost() != null
                    ? latestBill.getMaterialCost()
                    : (p.getMonthlyBudget() != null ? p.getMonthlyBudget().multiply(new BigDecimal("0.10")) : BigDecimal.ZERO);
            BigDecimal other = latestBill != null && latestBill.getOtherExpense() != null
                    ? latestBill.getOtherExpense() : BigDecimal.ZERO;

            BigDecimal totalCost = labor.add(material).add(other);
            BigDecimal profit = rev.subtract(totalCost);
            double marginPct = rev.compareTo(BigDecimal.ZERO) > 0
                    ? profit.multiply(BigDecimal.valueOf(100)).divide(rev, 1, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            marginSamples.add(marginPct);

            List<InspectionRecord> pInsp = inspByProject.getOrDefault(p.getId(), List.of());
            double avgScore = pInsp.isEmpty() ? 92.0
                    : Math.round(pInsp.stream().mapToInt(InspectionRecord::getScore).average().orElse(92.0) * 10.0) / 10.0;
            long pComplaints = complaintsByProject.getOrDefault(p.getId(), 0L);

            String riskLevel;
            String advice;
            if (marginPct < 20.0 || pComplaints >= 2 || avgScore < 75.0) {
                riskLevel = "RISK";
                advice = marginPct < 20.0
                        ? "毛利率偏低，建议复核驻场工时排班并控制耗材领用定额"
                        : "质量与投诉偏高，建议主管加密巡检频次并专项培训班组";
            } else if (marginPct < 32.0 || avgScore < 85.0) {
                riskLevel = "WATCH";
                advice = "经营表现中等，可通过错峰排班进一步提升人效 5%~8%";
            } else {
                riskLevel = "HEALTHY";
                advice = "高毛利标杆项目，建议沉淀作业 SOP 并在续约前推动增值扩项";
            }

            Map<String, Object> prow = new LinkedHashMap<>();
            prow.put("projectId", p.getId());
            prow.put("projectName", p.getProjectName());
            prow.put("billMonth", latestBill != null ? latestBill.getBillMonth() : YearMonth.now().toString());
            prow.put("monthlyRevenue", rev.setScale(2, RoundingMode.HALF_UP));
            prow.put("laborCost", labor.setScale(2, RoundingMode.HALF_UP));
            prow.put("materialCost", material.setScale(2, RoundingMode.HALF_UP));
            prow.put("otherExpense", other.setScale(2, RoundingMode.HALF_UP));
            prow.put("grossProfit", profit.setScale(2, RoundingMode.HALF_UP));
            prow.put("grossMarginPct", marginPct);
            prow.put("avgQualityScore", avgScore);
            prow.put("complaintCount", pComplaints);
            prow.put("riskLevel", riskLevel);
            prow.put("aiAdvice", advice);
            projectProfitability.add(prow);
        }
        projectProfitability.sort(Comparator.comparingDouble(m -> (Double) m.get("grossMarginPct")));

        // 2. Employee efficiency & reputation rankings
        Map<Long, ServiceTask> taskById = tasks.stream().collect(Collectors.toMap(ServiceTask::getId, t -> t, (a, b) -> a));
        Map<Long, List<TaskAssignment>> assignsByEmp = assignments.stream()
                .collect(Collectors.groupingBy(TaskAssignment::getEmployeeId));
        Map<Long, Integer> workMinutesByEmp = attendances.stream()
                .filter(a -> a.getEmployeeId() != null && a.getWorkMinutes() != null)
                .collect(Collectors.groupingBy(AttendanceRecord::getEmployeeId, Collectors.summingInt(AttendanceRecord::getWorkMinutes)));
        Map<Long, BigDecimal> salaryByEmp = salaries.stream()
                .filter(s -> s.getEmployeeId() != null && s.getTotalAmount() != null)
                .collect(Collectors.groupingBy(SalaryRecord::getEmployeeId,
                        Collectors.reducing(BigDecimal.ZERO, SalaryRecord::getTotalAmount, BigDecimal::add)));
        Map<Long, Long> complaintsByEmp = complaints.stream()
                .filter(c -> c.getResponsibleEmployeeId() != null)
                .collect(Collectors.groupingBy(CustomerComplaint::getResponsibleEmployeeId, Collectors.counting()));

        List<Map<String, Object>> employeeEfficiency = new ArrayList<>();
        for (Employee e : employees) {
            List<TaskAssignment> ea = assignsByEmp.getOrDefault(e.getId(), List.of());
            long totalAssigned = ea.size();
            long completed = ea.stream()
                    .map(a -> taskById.get(a.getTaskId()))
                    .filter(t -> t != null && "COMPLETED".equals(t.getTaskStatus()))
                    .count();
            double completionRate = totalAssigned == 0 ? 100.0 : Math.round(completed * 1000.0 / totalAssigned) / 10.0;
            double workHours = Math.round((workMinutesByEmp.getOrDefault(e.getId(), 0) / 60.0) * 10.0) / 10.0;
            BigDecimal totalSalary = salaryByEmp.getOrDefault(e.getId(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            long empComplaints = complaintsByEmp.getOrDefault(e.getId(), 0L);

            int effScore = (int) Math.round(
                    Math.min(100, 62 + completed * 8 + Math.min(12, workHours * 1.5)
                            + (completionRate >= 90 ? 8 : 0) - empComplaints * 18));
            effScore = Math.max(25, Math.min(100, effScore));

            String aiTag;
            if (empComplaints >= 2 || effScore < 60) {
                aiTag = "重点辅导";
            } else if (effScore >= 85 && empComplaints == 0) {
                aiTag = "金牌标杆";
            } else if (totalAssigned == 0) {
                aiTag = "产能待激活";
            } else {
                aiTag = "稳定主力";
            }

            Map<String, Object> erow = new LinkedHashMap<>();
            erow.put("employeeId", e.getId());
            erow.put("fullName", e.getFullName());
            erow.put("jobTitle", e.getJobTitle());
            erow.put("skillsCsv", e.getSkillsCsv());
            erow.put("totalAssignedTasks", totalAssigned);
            erow.put("completedTasks", completed);
            erow.put("completionRate", completionRate);
            erow.put("workHours", workHours);
            erow.put("settledSalary", totalSalary);
            erow.put("complaintCount", empComplaints);
            erow.put("efficiencyScore", effScore);
            erow.put("aiTag", aiTag);
            employeeEfficiency.add(erow);
        }
        employeeEfficiency.sort((a, b) -> Integer.compare((Integer) b.get("efficiencyScore"), (Integer) a.get("efficiencyScore")));

        // 3. Revenue & 30-day AI forecast
        BigDecimal homePaidTotal = payments.stream()
                .map(PaymentRecord::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal commercialPaidTotal = bills.stream()
                .map(CommercialMonthlyBill::getPaidAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCollectedRevenue = homePaidTotal.add(commercialPaidTotal);

        BigDecimal upcomingHomePipeline = homeOrders.stream()
                .filter(o -> !List.of("CANCELLED", "REFUNDED").contains(o.getOrderStatus()))
                .filter(o -> o.getScheduledDate() != null && !o.getScheduledDate().isBefore(LocalDate.now()))
                .map(o -> o.getPayableAmount() != null ? o.getPayableAmount() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal homeMonthlyBase = homePaidTotal.max(upcomingHomePipeline).max(new BigDecimal("1800"));
        BigDecimal baseline30d = commercialMrr.add(homeMonthlyBase.multiply(new BigDecimal("1.08"))).setScale(2, RoundingMode.HALF_UP);
        BigDecimal conservative30d = baseline30d.multiply(new BigDecimal("0.90")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal optimistic30d = baseline30d.multiply(new BigDecimal("1.16")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal lastMonthEst = baseline30d.multiply(new BigDecimal("0.93")).setScale(2, RoundingMode.HALF_UP);

        Map<String, Object> revenueForecast = new LinkedHashMap<>();
        revenueForecast.put("totalCollectedRevenue", totalCollectedRevenue.setScale(2, RoundingMode.HALF_UP));
        revenueForecast.put("commercialRecurringMonthly", commercialMrr.setScale(2, RoundingMode.HALF_UP));
        revenueForecast.put("upcomingHomePipeline", upcomingHomePipeline.setScale(2, RoundingMode.HALF_UP));
        revenueForecast.put("next30dConservative", conservative30d);
        revenueForecast.put("next30dBaseline", baseline30d);
        revenueForecast.put("next30dOptimistic", optimistic30d);
        revenueForecast.put("projectedGrowthPct", 7.5);
        revenueForecast.put("confidencePct", contracts.isEmpty() ? 78 : 88);
        revenueForecast.put("series", List.of(
                Map.of("label", "上月估算基线", "amount", lastMonthEst, "type", "HIST"),
                Map.of("label", "当前累计实收", "amount", totalCollectedRevenue.setScale(2, RoundingMode.HALF_UP), "type", "ACTUAL"),
                Map.of("label", "未来30天基准预测", "amount", baseline30d, "type", "FORECAST"),
                Map.of("label", "未来30天乐观预测", "amount", optimistic30d, "type", "OPTIMISTIC")
        ));

        // 4. Customer & Contract Churn Risk Radar
        List<Map<String, Object>> churnRisks = new ArrayList<>();
        // 4a. Customers with unresolved or severe complaints
        Map<Long, List<CustomerComplaint>> complaintsByCust = complaints.stream()
                .filter(c -> c.getCustomerId() != null)
                .collect(Collectors.groupingBy(CustomerComplaint::getCustomerId));
        for (Map.Entry<Long, List<CustomerComplaint>> entry : complaintsByCust.entrySet()) {
            long openCnt = entry.getValue().stream().filter(c -> !List.of("CLOSED", "RESOLVED").contains(c.getStatus())).count();
            long highCnt = entry.getValue().stream().filter(c -> List.of("HIGH", "CRITICAL").contains(c.getSeverity())).count();
            if (openCnt > 0 || highCnt > 0) {
                Customer cust = custById.get(entry.getKey());
                churnRisks.add(Map.of(
                        "riskLevel", openCnt > 0 ? "HIGH" : "MEDIUM",
                        "targetType", "CUSTOMER",
                        "targetName", cust != null ? cust.getCustomerName() : ("客户 #" + entry.getKey()),
                        "reason", String.format("存在 %d 条未闭环投诉（高严重度 %d 条）", openCnt, highCnt),
                        "suggestedAction", "24 小时内由主管回访致歉，安排金牌保洁员免费返工并赠送复购券"
                ));
            }
        }
        // 4b. Commercial contracts expiring within 90 days
        for (ServiceContract c : contracts) {
            if ("ACTIVE".equals(c.getStatus()) && c.getEndDate() != null) {
                long daysLeft = ChronoUnit.DAYS.between(LocalDate.now(), c.getEndDate());
                if (daysLeft <= 90) {
                    Customer cust = c.getCustomerId() != null ? custById.get(c.getCustomerId()) : null;
                    churnRisks.add(Map.of(
                            "riskLevel", daysLeft <= 30 ? "HIGH" : "MEDIUM",
                            "targetType", "CONTRACT",
                            "targetName", c.getContractName() + (cust != null ? "（" + cust.getCustomerName() + "）" : ""),
                            "reason", String.format("商业合同将于 %s 到期（剩余 %d 天，月合同额 ¥%s）",
                                    c.getEndDate(), daysLeft, c.getMonthlyAmount()),
                            "suggestedAction", "提前整理近 3 个月巡检达标报告与服务亮点，启动大客户续约洽谈"
                    ));
                }
            }
        }

        // 5. Health Score (4 dimensions)
        long completedTasks = tasks.stream().filter(t -> "COMPLETED".equals(t.getTaskStatus())).count();
        double taskCompletionRate = tasks.isEmpty() ? 100.0 : Math.round(completedTasks * 1000.0 / tasks.size()) / 10.0;
        double avgQualityScore = inspections.isEmpty() ? 94.0
                : Math.round(inspections.stream().mapToInt(InspectionRecord::getScore).average().orElse(94.0) * 10.0) / 10.0;
        double avgMarginPct = marginSamples.isEmpty() ? 36.0
                : Math.round(marginSamples.stream().mapToDouble(Double::doubleValue).average().orElse(36.0) * 10.0) / 10.0;
        long openComplaints = complaints.stream().filter(c -> List.of("OPEN", "INVESTIGATING").contains(c.getStatus())).count();
        long openRects = rectifications.stream().filter(r -> List.of("OPEN", "SUBMITTED").contains(r.getStatus())).count();
        List<InventoryItem> lowStockList = inventoryItems.stream()
                .filter(i -> i.getCurrentStock() != null && i.getMinStock() != null && i.getCurrentStock().compareTo(i.getMinStock()) <= 0)
                .toList();

        int revenueHealth = Math.min(100, 68 + (totalCollectedRevenue.compareTo(BigDecimal.ZERO) > 0 ? 18 : 0)
                + (commercialMrr.compareTo(BigDecimal.ZERO) > 0 ? 12 : 0));
        int marginHealth = (int) Math.max(35, Math.min(100, Math.round(avgMarginPct * 2.1 + 15)));
        int efficiencyHealth = (int) Math.max(40, Math.min(100, Math.round(taskCompletionRate * 0.75 + 22)));
        int qualityHealth = (int) Math.max(30, Math.min(100, Math.round(avgQualityScore - openComplaints * 8 - openRects * 4)));
        int healthScore = (int) Math.round(
                revenueHealth * 0.25 + marginHealth * 0.25 + efficiencyHealth * 0.25 + qualityHealth * 0.25);

        // 6. Prioritized AI Executive Insights
        List<Map<String, Object>> aiInsights = new ArrayList<>();
        if (openComplaints > 0) {
            aiInsights.add(Map.of(
                    "level", "CRITICAL",
                    "category", "服务质量",
                    "title", "存在 " + openComplaints + " 起未闭环客户投诉，影响复购与口碑",
                    "metricEvidence", "当前未关闭投诉 " + openComplaints + " 起，待验收整改 " + openRects + " 项",
                    "recommendation", "优先使用「智能派单推荐」指派零投诉金牌员工执行返工任务，并在 24 小时内回访结案",
                    "expectedImpact", "预计可挽回客户流失风险并提升客户满意度 8%~12%"
            ));
        }
        if (!lowStockList.isEmpty()) {
            String names = lowStockList.stream().map(InventoryItem::getItemName).limit(3).collect(Collectors.joining("、"));
            aiInsights.add(Map.of(
                    "level", "WARNING",
                    "category", "物资供应",
                    "title", lowStockList.size() + " 种核心保洁耗材跌破安全库存线",
                    "metricEvidence", "预警物资：" + names,
                    "recommendation", "立即发起集中采购补货，并将耗材出库与商业项目月度账单自动挂钩防超领",
                    "expectedImpact", "避免现场断供停工，降低紧急采购溢价约 10%"
            ));
        }
        projectProfitability.stream().filter(p -> !"HEALTHY".equals(p.get("riskLevel"))).findFirst().ifPresent(p ->
                aiInsights.add(Map.of(
                        "level", "WARNING",
                        "category", "商业毛利",
                        "title", "商业项目「" + p.get("projectName") + "」毛利率需重点关注",
                        "metricEvidence", String.format("当前毛利率 %.1f%%，巡检均分 %.1f 分", p.get("grossMarginPct"), p.get("avgQualityScore")),
                        "recommendation", String.valueOf(p.get("aiAdvice")),
                        "expectedImpact", "优化排班与耗材定额后预计可提升项目毛利率 4~6 个百分点"
                )));

        long idleEmps = employeeEfficiency.stream().filter(e -> "产能待激活".equals(e.get("aiTag"))).count();
        if (idleEmps > 0) {
            aiInsights.add(Map.of(
                    "level", "OPPORTUNITY",
                    "category", "智能调度",
                    "title", "发现 " + idleEmps + " 名员工近期派单负荷偏低，具备增收承接空间",
                    "metricEvidence", "当前任务完成率 " + taskCompletionRate + "%，可承接更多高峰期家庭深度保洁单",
                    "recommendation", "派单时启用「一键采纳智能推荐」，按负载均衡与就近原则自动倾斜空闲人力",
                    "expectedImpact", "预计可降低空驶通勤时间 18%，月度人效提升 12%"
            ));
        }
        aiInsights.add(Map.of(
                "level", "OPPORTUNITY",
                "category", "营收增长",
                "title", "未来 30 天基准营收预测 ¥" + baseline30d + "（置信度 " + revenueForecast.get("confidencePct") + "%）",
                "metricEvidence", "商业月度经常性收入 ¥" + commercialMrr.setScale(2, RoundingMode.HALF_UP) + " + 家庭预约管道 ¥" + upcomingHomePipeline.setScale(2, RoundingMode.HALF_UP),
                "recommendation", "针对历史家庭老客户推送季度油烟机/擦玻璃组合套餐，放大高毛利家庭复购",
                "expectedImpact", "有望冲击乐观预测区间 ¥" + optimistic30d
        ));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", java.time.LocalDateTime.now().toString());
        result.put("aiEngineMode", StringUtils.hasText(aiApiKey) ? "HYBRID_LLM" : "CITYCLEAN_DOMAIN_AI");
        result.put("healthScore", healthScore);
        result.put("healthDimensions", Map.of(
                "revenueHealth", revenueHealth,
                "marginHealth", marginHealth,
                "efficiencyHealth", efficiencyHealth,
                "qualityHealth", qualityHealth
        ));
        result.put("kpiSummary", Map.of(
                "totalCollectedRevenue", totalCollectedRevenue.setScale(2, RoundingMode.HALF_UP),
                "commercialMrr", commercialMrr.setScale(2, RoundingMode.HALF_UP),
                "avgGrossMarginPct", avgMarginPct,
                "taskCompletionRate", taskCompletionRate,
                "avgQualityScore", avgQualityScore,
                "openComplaints", openComplaints,
                "lowStockCount", lowStockList.size()
        ));
        result.put("projectProfitability", projectProfitability);
        result.put("employeeEfficiency", employeeEfficiency);
        result.put("revenueForecast", revenueForecast);
        result.put("churnRisks", churnRisks);
        result.put("aiInsights", aiInsights);
        return result;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> askAssistant(String question) {
        String q = question != null ? question.trim() : "";
        if (!StringUtils.hasText(q)) {
            q = "请给我一份当前企业的综合经营诊断建议";
        }
        Map<String, Object> analytics = getExecutiveAnalytics();

        // Optional external OpenAI-compatible LLM enhancement if configured
        if (StringUtils.hasText(aiApiKey)) {
            String llmReply = tryExternalLlm(q, analytics);
            if (StringUtils.hasText(llmReply)) {
                return Map.of(
                        "question", q,
                        "engine", "EXTERNAL_LLM (" + aiModel + ")",
                        "answer", llmReply,
                        "highlights", extractQuickHighlights(analytics)
                );
            }
        }

        // Deterministic CityClean Domain Intelligence Engine (always available, grounded in live tenant metrics)
        String answer = buildDomainAnswer(q, analytics);
        return Map.of(
                "question", q,
                "engine", "CITYCLEAN_DOMAIN_AI",
                "answer", answer,
                "highlights", extractQuickHighlights(analytics)
        );
    }

    public AiInsightReport generateAndSaveReport() {
        Map<String, Object> analytics = getExecutiveAnalytics();
        int score = (Integer) analytics.get("healthScore");
        @SuppressWarnings("unchecked")
        Map<String, Object> kpi = (Map<String, Object>) analytics.get("kpiSummary");
        @SuppressWarnings("unchecked")
        Map<String, Object> forecast = (Map<String, Object>) analytics.get("revenueForecast");

        String summary = String.format(
                "本期企业经营健康指数 %d 分。累计实收 ¥%s，商业月度经常性收入 ¥%s，商业项目平均毛利率 %.1f%%，任务完成率 %.1f%%，巡检均分 %.1f 分；未来 30 天基准营收预测 ¥%s（未闭环投诉 %s 起，低库存预警 %s 项）。",
                score,
                kpi.get("totalCollectedRevenue"),
                kpi.get("commercialMrr"),
                ((Number) kpi.get("avgGrossMarginPct")).doubleValue(),
                ((Number) kpi.get("taskCompletionRate")).doubleValue(),
                ((Number) kpi.get("avgQualityScore")).doubleValue(),
                forecast.get("next30dBaseline"),
                kpi.get("openComplaints"),
                kpi.get("lowStockCount")
        );

        String insightsJson;
        try {
            insightsJson = objectMapper.writeValueAsString(analytics.get("aiInsights"));
        } catch (Exception e) {
            insightsJson = "[]";
        }

        LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
        AiInsightReport report = new AiInsightReport();
        report.setReportPeriod(YearMonth.now().toString());
        report.setHealthScore(score);
        report.setSummaryText(summary);
        report.setInsightsJson(insightsJson);
        report.setGeneratedBy(String.valueOf(analytics.get("aiEngineMode")));
        report.setOperatorName(user != null ? user.getRealName() : "系统自动生成");
        reportMapper.insert(report);
        return report;
    }

    public List<AiInsightReport> listReports() {
        return reportMapper.selectList(new LambdaQueryWrapper<AiInsightReport>()
                .orderByDesc(AiInsightReport::getId)
                .last("LIMIT 20"));
    }

    @SuppressWarnings("unchecked")
    private String buildDomainAnswer(String q, Map<String, Object> analytics) {
        Map<String, Object> kpi = (Map<String, Object>) analytics.get("kpiSummary");
        Map<String, Object> forecast = (Map<String, Object>) analytics.get("revenueForecast");
        List<Map<String, Object>> projects = (List<Map<String, Object>>) analytics.get("projectProfitability");
        List<Map<String, Object>> emps = (List<Map<String, Object>>) analytics.get("employeeEfficiency");
        List<Map<String, Object>> churns = (List<Map<String, Object>>) analytics.get("churnRisks");
        List<Map<String, Object>> insights = (List<Map<String, Object>>) analytics.get("aiInsights");

        StringBuilder sb = new StringBuilder();
        if (q.contains("毛利") || q.contains("成本") || q.contains("项目")) {
            sb.append(String.format("【商业项目毛利诊断】当前商业项目平均毛利率 %.1f%%，月度经常性合同额 ¥%s。\n",
                    ((Number) kpi.get("avgGrossMarginPct")).doubleValue(), kpi.get("commercialMrr")));
            if (projects.isEmpty()) {
                sb.append("当前租户暂无商业保洁项目，建议先在商业保洁模块录入合同与项目。");
            } else {
                for (Map<String, Object> p : projects) {
                    sb.append(String.format("• %s：月收入 ¥%s，毛利 ¥%s（毛利率 %.1f%%），巡检 %.1f 分 → %s\n",
                            p.get("projectName"), p.get("monthlyRevenue"), p.get("grossProfit"),
                            ((Number) p.get("grossMarginPct")).doubleValue(),
                            ((Number) p.get("avgQualityScore")).doubleValue(),
                            p.get("aiAdvice")));
                }
            }
        } else if (q.contains("流失") || q.contains("客户") || q.contains("续约")) {
            sb.append(String.format("【客户流失与续约雷达】共识别 %d 项潜在风险：\n", churns.size()));
            if (churns.isEmpty()) {
                sb.append("• 当前所有客户与商业合同均处于健康状态，无高风险流失预警！建议对高价值客户主动推送季度增值深度保洁。");
            } else {
                for (Map<String, Object> r : churns) {
                    sb.append(String.format("• [%s] %s：%s。建议动作：%s\n",
                            r.get("riskLevel"), r.get("targetName"), r.get("reason"), r.get("suggestedAction")));
                }
            }
        } else if (q.contains("员工") || q.contains("人效") || q.contains("保洁员") || q.contains("绩效") || q.contains("派单")) {
            sb.append(String.format("【员工人效与智能排班诊断】当前在职评估 %d 人，整体任务完成率 %.1f%%：\n",
                    emps.size(), ((Number) kpi.get("taskCompletionRate")).doubleValue()));
            for (Map<String, Object> e : emps.stream().limit(5).toList()) {
                sb.append(String.format("• %s（%s）：人效评分 %s 分，已完成 %s/%s 单，累计工时 %s h，投诉 %s 次 [%s]\n",
                        e.get("fullName"), e.get("jobTitle"), e.get("efficiencyScore"),
                        e.get("completedTasks"), e.get("totalAssignedTasks"),
                        e.get("workHours"), e.get("complaintCount"), e.get("aiTag")));
            }
            sb.append("建议：派单时使用「一键采纳智能推荐」，优先将高难度订单分配给金牌标杆员工，同时平衡空闲员工负荷。");
        } else if (q.contains("营收") || q.contains("预测") || q.contains("收入") || q.contains("财务")) {
            sb.append(String.format("【营收与未来 30 天 AI 预测】当前累计实收 ¥%s，商业 MRR ¥%s，待执行家庭订单管道 ¥%s。\n",
                    forecast.get("totalCollectedRevenue"), forecast.get("commercialRecurringMonthly"), forecast.get("upcomingHomePipeline")));
            sb.append(String.format("• 保守预测：¥%s\n• 基准预测：¥%s（环比约 +%s%%，置信度 %s%%）\n• 乐观预测：¥%s\n",
                    forecast.get("next30dConservative"), forecast.get("next30dBaseline"),
                    forecast.get("projectedGrowthPct"), forecast.get("confidencePct"), forecast.get("next30dOptimistic")));
            sb.append("增长抓手：提升家庭保洁老客复购频次，并确保商业月度账单按期开票回款。");
        } else if (q.contains("投诉") || q.contains("库存") || q.contains("风险") || q.contains("告警")) {
            sb.append(String.format("【质量与供应链风险速览】未闭环投诉 %s 起，低库存预警耗材 %s 项，巡检平均分 %.1f 分。\n",
                    kpi.get("openComplaints"), kpi.get("lowStockCount"),
                    ((Number) kpi.get("avgQualityScore")).doubleValue()));
            for (Map<String, Object> ins : insights) {
                sb.append(String.format("• [%s] %s — %s\n", ins.get("level"), ins.get("title"), ins.get("recommendation")));
            }
        } else {
            sb.append(String.format("【CityClean AI 经营综合简报】企业当前综合健康指数 %s 分。\n", analytics.get("healthScore")));
            sb.append(String.format("• 营收与预测：累计实收 ¥%s，未来 30 天基准预测 ¥%s。\n",
                    kpi.get("totalCollectedRevenue"), forecast.get("next30dBaseline")));
            sb.append(String.format("• 盈利与履约：商业项目平均毛利率 %.1f%%，任务完成率 %.1f%%，巡检均分 %.1f 分。\n",
                    ((Number) kpi.get("avgGrossMarginPct")).doubleValue(),
                    ((Number) kpi.get("taskCompletionRate")).doubleValue(),
                    ((Number) kpi.get("avgQualityScore")).doubleValue()));
            sb.append("• 核心优先行动：\n");
            for (Map<String, Object> ins : insights.stream().limit(3).toList()) {
                sb.append(String.format("  - [%s] %s（%s）\n", ins.get("category"), ins.get("title"), ins.get("recommendation")));
            }
        }
        return sb.toString().trim();
    }

    @SuppressWarnings("unchecked")
    private List<String> extractQuickHighlights(Map<String, Object> analytics) {
        Map<String, Object> kpi = (Map<String, Object>) analytics.get("kpiSummary");
        Map<String, Object> forecast = (Map<String, Object>) analytics.get("revenueForecast");
        return List.of(
                "经营健康分：" + analytics.get("healthScore") + " 分",
                "平均毛利率：" + kpi.get("avgGrossMarginPct") + "%",
                "30天基准预测：¥" + forecast.get("next30dBaseline"),
                "未闭环投诉：" + kpi.get("openComplaints") + " 起"
        );
    }

    private String tryExternalLlm(String question, Map<String, Object> analytics) {
        try {
            String context = objectMapper.writeValueAsString(Map.of(
                    "healthScore", analytics.get("healthScore"),
                    "kpiSummary", analytics.get("kpiSummary"),
                    "revenueForecast", analytics.get("revenueForecast"),
                    "churnRisks", analytics.get("churnRisks"),
                    "aiInsights", analytics.get("aiInsights")
            ));
            Map<String, Object> body = Map.of(
                    "model", aiModel,
                    "temperature", 0.3,
                    "messages", List.of(
                            Map.of("role", "system", "content", "你是 CityClean 家政与商业保洁 SaaS 企业的首席经营分析顾问。请严格基于提供的 JSON 实时经营数据，用简洁专业的中文给出数据洞察与可执行行动建议。"),
                            Map.of("role", "user", "content", "实时经营数据：\n" + context + "\n\n管理者提问：" + question)
                    )
            );
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(aiBaseUrl.replaceAll("/+$", "") + "/chat/completions"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + aiApiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                return root.path("choices").path(0).path("message").path("content").asText(null);
            }
        } catch (Exception e) {
            log.warn("External LLM call failed, falling back to CityClean Domain AI: {}", e.getMessage());
        }
        return null;
    }
}
