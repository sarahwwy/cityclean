package com.cityclean.analytics.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.commercial.entity.CleaningProject;
import com.cityclean.commercial.entity.CustomerComplaint;
import com.cityclean.commercial.entity.InspectionRecord;
import com.cityclean.commercial.entity.Rectification;
import com.cityclean.commercial.mapper.CleaningProjectMapper;
import com.cityclean.commercial.mapper.CustomerComplaintMapper;
import com.cityclean.commercial.mapper.InspectionRecordMapper;
import com.cityclean.commercial.mapper.RectificationMapper;
import com.cityclean.common.api.Result;
import com.cityclean.crm.mapper.CustomerMapper;
import com.cityclean.home.entity.HomeOrder;
import com.cityclean.home.entity.PaymentRecord;
import com.cityclean.home.mapper.HomeOrderMapper;
import com.cityclean.home.mapper.PaymentRecordMapper;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.resource.entity.InventoryItem;
import com.cityclean.resource.mapper.InventoryItemMapper;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.mapper.AttendanceRecordMapper;
import com.cityclean.task.mapper.ServiceTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/tenant/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final CustomerMapper customerMapper;
    private final EmployeeMapper employeeMapper;
    private final HomeOrderMapper homeOrderMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final CleaningProjectMapper projectMapper;
    private final InspectionRecordMapper inspectionMapper;
    private final RectificationMapper rectificationMapper;
    private final CustomerComplaintMapper complaintMapper;
    private final InventoryItemMapper inventoryMapper;
    private final ServiceTaskMapper taskMapper;
    private final AttendanceRecordMapper attendanceMapper;

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        LocalDate today = LocalDate.now();

        long totalCustomers = customerMapper.selectCount(null);
        long totalEmployees = employeeMapper.selectCount(null);

        List<HomeOrder> allOrders = homeOrderMapper.selectList(null);
        long todayOrders = allOrders.stream().filter(o -> today.equals(o.getScheduledDate())).count();
        long pendingDispatchOrders = allOrders.stream().filter(o -> "PENDING_DISPATCH".equals(o.getOrderStatus())).count();

        List<PaymentRecord> payments = paymentRecordMapper.selectList(null);
        BigDecimal totalRevenue = payments.stream()
                .map(PaymentRecord::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<CleaningProject> projects = projectMapper.selectList(
                new LambdaQueryWrapper<CleaningProject>().eq(CleaningProject::getStatus, "ACTIVE"));

        List<ServiceTask> tasks = taskMapper.selectList(null);
        long todayTasks = tasks.stream().filter(t -> today.equals(t.getScheduledDate())).count();
        long completedTasks = tasks.stream().filter(t -> "COMPLETED".equals(t.getTaskStatus())).count();
        double taskCompletionRate = tasks.isEmpty() ? 0.0 : Math.round(completedTasks * 1000.0 / tasks.size()) / 10.0;

        long abnormalAttendance = attendanceMapper.selectCount(
                new LambdaQueryWrapper<AttendanceRecord>().eq(AttendanceRecord::getStatus, "ABNORMAL_PENDING"));
        long openRectifications = rectificationMapper.selectCount(
                new LambdaQueryWrapper<Rectification>().in(Rectification::getStatus, List.of("OPEN", "SUBMITTED")));
        long openComplaints = complaintMapper.selectCount(
                new LambdaQueryWrapper<CustomerComplaint>().in(CustomerComplaint::getStatus, List.of("OPEN", "INVESTIGATING")));
        long lowStockItems = inventoryMapper.selectList(null).stream()
                .filter(i -> i.getCurrentStock() != null && i.getMinStock() != null && i.getCurrentStock().compareTo(i.getMinStock()) <= 0)
                .count();

        List<InspectionRecord> inspections = inspectionMapper.selectList(null);
        double avgQualityScore = inspections.isEmpty() ? 100.0 :
                Math.round(inspections.stream().mapToInt(InspectionRecord::getScore).average().orElse(100.0) * 10.0) / 10.0;

        Map<String, Long> orderStatusCounts = new LinkedHashMap<>();
        for (HomeOrder o : allOrders) {
            orderStatusCounts.merge(o.getOrderStatus(), 1L, Long::sum);
        }

        Map<String, Long> taskSourceCounts = new LinkedHashMap<>();
        for (ServiceTask t : tasks) {
            taskSourceCounts.merge(t.getSourceType(), 1L, Long::sum);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCustomers", totalCustomers);
        data.put("totalEmployees", totalEmployees);
        data.put("totalHomeOrders", allOrders.size());
        data.put("todayHomeOrders", todayOrders);
        data.put("pendingDispatchOrders", pendingDispatchOrders);
        data.put("activeCommercialProjects", projects.size());
        data.put("totalTasks", tasks.size());
        data.put("todayTasks", todayTasks);
        data.put("taskCompletionRate", taskCompletionRate);
        data.put("totalCollectedRevenue", totalRevenue);
        data.put("abnormalAttendanceCount", abnormalAttendance);
        data.put("openRectifications", openRectifications);
        data.put("openComplaints", openComplaints);
        data.put("lowStockItems", lowStockItems);
        data.put("avgQualityScore", avgQualityScore);
        data.put("orderStatusDistribution", orderStatusCounts);
        data.put("taskSourceDistribution", taskSourceCounts);
        return Result.ok(data);
    }
}
