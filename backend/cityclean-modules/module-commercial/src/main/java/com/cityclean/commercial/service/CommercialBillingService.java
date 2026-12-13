package com.cityclean.commercial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.commercial.entity.*;
import com.cityclean.commercial.mapper.*;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.infra.notification.NotificationService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.resource.service.ResourceService;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.mapper.AttendanceRecordMapper;
import com.cityclean.task.mapper.ServiceTaskMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommercialBillingService {

    private final CommercialMonthlyBillMapper billMapper;
    private final CommercialBillPaymentMapper billPaymentMapper;
    private final CleaningProjectMapper projectMapper;
    private final ServiceContractMapper contractMapper;
    private final InspectionRecordMapper inspectionMapper;
    private final ServiceTaskMapper taskMapper;
    private final AttendanceRecordMapper attendanceMapper;
    private final EmployeeMapper employeeMapper;
    private final CustomerService customerService;
    private final ResourceService resourceService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public List<Map<String, Object>> listBills(String billMonth, Long projectId) {
        LambdaQueryWrapper<CommercialMonthlyBill> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(billMonth)) qw.eq(CommercialMonthlyBill::getBillMonth, billMonth);
        if (projectId != null) qw.eq(CommercialMonthlyBill::getProjectId, projectId);
        List<CommercialMonthlyBill> bills = billMapper.selectList(qw.orderByDesc(CommercialMonthlyBill::getBillMonth).orderByDesc(CommercialMonthlyBill::getId));

        Map<Long, CleaningProject> projMap = projectMapper.selectList(null)
                .stream().collect(Collectors.toMap(CleaningProject::getId, p -> p));
        Map<Long, Customer> custMap = customerService.listCustomers(null, null)
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));

        List<Map<String, Object>> out = new ArrayList<>();
        for (CommercialMonthlyBill b : bills) {
            CleaningProject p = projMap.get(b.getProjectId());
            Customer c = custMap.get(b.getCustomerId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId());
            m.put("billNo", b.getBillNo());
            m.put("billMonth", b.getBillMonth());
            m.put("projectId", b.getProjectId());
            m.put("projectName", p != null ? p.getProjectName() : "");
            m.put("customerId", b.getCustomerId());
            m.put("customerName", c != null ? c.getCustomerName() : "");
            m.put("contractRevenue", b.getContractRevenue());
            m.put("laborCost", b.getLaborCost());
            m.put("materialCost", b.getMaterialCost());
            m.put("otherExpense", b.getOtherExpense());
            m.put("grossProfit", b.getGrossProfit());
            m.put("grossMarginPct", b.getGrossMarginPct());
            m.put("totalWorkHours", b.getTotalWorkHours());
            m.put("taskCompletionRate", b.getTaskCompletionRate());
            m.put("avgQualityScore", b.getAvgQualityScore());
            m.put("paidAmount", b.getPaidAmount());
            m.put("billStatus", b.getBillStatus());
            m.put("issuedAt", b.getIssuedAt());
            out.add(m);
        }
        return out;
    }

    /**
     * Idempotent monthly bill generator for active commercial projects.
     * Re-computes real labor, material (stock OUT), and other expenses for DRAFT bills; preserves ISSUED/PAID bills.
     */
    @Transactional
    public Map<String, Object> generateMonthlyBills(String billMonthStr, Long projectId) {
        YearMonth ym = StringUtils.hasText(billMonthStr) ? YearMonth.parse(billMonthStr) : YearMonth.now();
        String monthKey = ym.toString();
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        LambdaQueryWrapper<CleaningProject> pqw = new LambdaQueryWrapper<CleaningProject>().eq(CleaningProject::getStatus, "ACTIVE");
        if (projectId != null) pqw.eq(CleaningProject::getId, projectId);
        List<CleaningProject> projects = projectMapper.selectList(pqw);

        Map<Long, Employee> empMap = employeeMapper.selectList(null)
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));

        int createdCount = 0;
        int updatedCount = 0;
        List<CommercialMonthlyBill> results = new ArrayList<>();

        for (CleaningProject proj : projects) {
            CommercialMonthlyBill existing = billMapper.selectOne(new LambdaQueryWrapper<CommercialMonthlyBill>()
                    .eq(CommercialMonthlyBill::getProjectId, proj.getId())
                    .eq(CommercialMonthlyBill::getBillMonth, monthKey));

            if (existing != null && !"DRAFT".equals(existing.getBillStatus())) {
                results.add(existing);
                continue;
            }

            ServiceContract ct = contractMapper.selectById(proj.getContractId());
            BigDecimal revenue = (ct != null && ct.getMonthlyAmount() != null)
                    ? ct.getMonthlyAmount()
                    : (proj.getMonthlyBudget() != null ? proj.getMonthlyBudget() : BigDecimal.ZERO);

            // 1. Real labor cost from monthly project attendance
            List<AttendanceRecord> atts = attendanceMapper.selectList(new LambdaQueryWrapper<AttendanceRecord>()
                    .eq(AttendanceRecord::getProjectId, proj.getId())
                    .ge(AttendanceRecord::getAttendanceDate, start)
                    .le(AttendanceRecord::getAttendanceDate, end));
            int totalMins = 0;
            BigDecimal laborCost = BigDecimal.ZERO;
            for (AttendanceRecord a : atts) {
                int mins = a.getWorkMinutes() != null ? a.getWorkMinutes() : 0;
                totalMins += mins;
                Employee emp = empMap.get(a.getEmployeeId());
                BigDecimal rate = (emp != null && emp.getHourlyRate() != null) ? emp.getHourlyRate() : new BigDecimal("45.00");
                laborCost = laborCost.add(rate.multiply(BigDecimal.valueOf(mins / 60.0)));
            }
            laborCost = laborCost.setScale(2, RoundingMode.HALF_UP);
            BigDecimal workHours = BigDecimal.valueOf(totalMins / 60.0).setScale(2, RoundingMode.HALF_UP);

            // 2. Real material cost from stock OUT transactions + real other expenses
            BigDecimal materialCost = resourceService.sumMaterialCostForProject(proj.getId(), ym);
            BigDecimal otherExpense = resourceService.sumOtherExpenseForProject(proj.getId(), ym);

            BigDecimal grossProfit = revenue.subtract(laborCost).subtract(materialCost).subtract(otherExpense)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal marginPct = revenue.compareTo(BigDecimal.ZERO) > 0
                    ? grossProfit.multiply(BigDecimal.valueOf(100)).divide(revenue, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            // 3. Operational KPIs for that month
            List<ServiceTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ServiceTask>()
                    .eq(ServiceTask::getProjectId, proj.getId())
                    .ge(ServiceTask::getScheduledDate, start)
                    .le(ServiceTask::getScheduledDate, end));
            long completedTasks = tasks.stream().filter(t -> "COMPLETED".equals(t.getTaskStatus())).count();
            BigDecimal completionRate = tasks.isEmpty() ? new BigDecimal("100.00")
                    : BigDecimal.valueOf(completedTasks * 100.0 / tasks.size()).setScale(2, RoundingMode.HALF_UP);

            List<InspectionRecord> insps = inspectionMapper.selectList(new LambdaQueryWrapper<InspectionRecord>()
                    .eq(InspectionRecord::getProjectId, proj.getId())
                    .ge(InspectionRecord::getInspectedAt, start.atStartOfDay())
                    .le(InspectionRecord::getInspectedAt, end.atTime(23, 59, 59)));
            BigDecimal avgScore = insps.isEmpty() ? new BigDecimal("100.00")
                    : BigDecimal.valueOf(insps.stream().mapToInt(InspectionRecord::getScore).average().orElse(100.0))
                    .setScale(2, RoundingMode.HALF_UP);

            CommercialMonthlyBill bill = existing != null ? existing : new CommercialMonthlyBill();
            if (bill.getId() == null) {
                bill.setBillNo("BILL-" + monthKey.replace("-", "") + "-" + proj.getId() + "-" + (100 + new Random().nextInt(900)));
                bill.setProjectId(proj.getId());
                bill.setContractId(proj.getContractId());
                bill.setCustomerId(proj.getCustomerId());
                bill.setBillMonth(monthKey);
                bill.setPaidAmount(BigDecimal.ZERO);
                bill.setBillStatus("DRAFT");
            }
            bill.setContractRevenue(revenue);
            bill.setLaborCost(laborCost);
            bill.setMaterialCost(materialCost);
            bill.setOtherExpense(otherExpense);
            bill.setGrossProfit(grossProfit);
            bill.setGrossMarginPct(marginPct);
            bill.setTotalWorkHours(workHours);
            bill.setTaskCompletionRate(completionRate);
            bill.setAvgQualityScore(avgScore);

            if (bill.getId() == null) {
                billMapper.insert(bill);
                createdCount++;
                notificationService.sendToTenantAdmins(
                        "BILLING",
                        "商业项目月度账单已生成：" + proj.getProjectName(),
                        String.format("%s 月账单（%s）已自动核算：合同收入 ¥%s，人工 ¥%s，耗材 ¥%s，毛利 ¥%s（%.1f%%）。",
                                monthKey, bill.getBillNo(), revenue, laborCost, materialCost, grossProfit, marginPct),
                        "COMMERCIAL_BILL",
                        bill.getId());
            } else {
                billMapper.updateById(bill);
                updatedCount++;
            }
            results.add(bill);
        }

        return Map.of(
                "billMonth", monthKey,
                "createdCount", createdCount,
                "updatedCount", updatedCount,
                "bills", results
        );
    }

    @Transactional
    public CommercialMonthlyBill issueBill(Long billId) {
        CommercialMonthlyBill bill = getBillOrThrow(billId);
        if (!"DRAFT".equals(bill.getBillStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "仅草稿状态账单可确认出账");
        }
        bill.setBillStatus("ISSUED");
        bill.setIssuedAt(LocalDateTime.now());
        billMapper.updateById(bill);

        auditLogService.record("FINANCE", "ISSUE_COMMERCIAL_BILL", "COMMERCIAL_BILL", billId,
                "商业月度账单出账: " + bill.getBillNo() + " ¥" + bill.getContractRevenue());
        notificationService.sendToTenantAdmins(
                "BILLING",
                "商业账单已出账待收款：" + bill.getBillNo(),
                String.format("账期 %s 应收金额 ¥%s，请财务跟进企业客户开票与回款。", bill.getBillMonth(), bill.getContractRevenue()),
                "COMMERCIAL_BILL",
                billId);
        return bill;
    }

    @Transactional
    public CommercialMonthlyBill recordBillPayment(Long billId, PaymentReq req) {
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "收款金额必须大于 0");
        }
        CommercialMonthlyBill bill = getBillOrThrow(billId);

        CommercialBillPayment rec = new CommercialBillPayment();
        rec.setBizType("COMMERCIAL_BILL");
        rec.setBizId(billId);
        rec.setRecordType("PAYMENT");
        rec.setAmount(req.getAmount());
        rec.setPaymentMethod(StringUtils.hasText(req.getPaymentMethod()) ? req.getPaymentMethod() : "BANK_TRANSFER");
        rec.setReferenceNo(req.getReferenceNo());
        rec.setRemark(StringUtils.hasText(req.getRemark()) ? req.getRemark() : ("商业账单回款 " + bill.getBillNo()));
        rec.setOperatorUserId(SecurityContextHelper.getUserId());
        billPaymentMapper.insert(rec);

        BigDecimal newPaid = bill.getPaidAmount().add(req.getAmount());
        bill.setPaidAmount(newPaid);
        bill.setBillStatus(newPaid.compareTo(bill.getContractRevenue()) >= 0 ? "PAID" : "PARTIAL_PAID");
        if (bill.getIssuedAt() == null) bill.setIssuedAt(LocalDateTime.now());
        billMapper.updateById(bill);

        auditLogService.record("FINANCE", "PAY_COMMERCIAL_BILL", "COMMERCIAL_BILL", billId,
                "商业账单回款 ¥" + req.getAmount() + " (" + bill.getBillStatus() + ")");
        return bill;
    }

    private CommercialMonthlyBill getBillOrThrow(Long id) {
        CommercialMonthlyBill b = billMapper.selectById(id);
        if (b == null) throw new BizException(ErrorCode.NOT_FOUND, "商业月度账单不存在");
        return b;
    }

    @Data
    public static class PaymentReq {
        private BigDecimal amount;
        private String paymentMethod;
        private String referenceNo;
        private String remark;
    }
}
