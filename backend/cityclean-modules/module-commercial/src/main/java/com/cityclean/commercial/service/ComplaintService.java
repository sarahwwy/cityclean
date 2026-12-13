package com.cityclean.commercial.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.commercial.entity.CustomerComplaint;
import com.cityclean.commercial.mapper.CustomerComplaintMapper;
import com.cityclean.common.enums.TaskSourceType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.infra.notification.NotificationService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.service.UnifiedTaskService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ComplaintService {

    private final CustomerComplaintMapper complaintMapper;
    private final CustomerService customerService;
    private final EmployeeMapper employeeMapper;
    private final UnifiedTaskService taskService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public List<Map<String, Object>> listComplaints(String status, String severity) {
        LambdaQueryWrapper<CustomerComplaint> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(CustomerComplaint::getStatus, status);
        if (StringUtils.hasText(severity)) qw.eq(CustomerComplaint::getSeverity, severity);
        List<CustomerComplaint> list = complaintMapper.selectList(qw.orderByDesc(CustomerComplaint::getId));

        Map<Long, Customer> custMap = customerService.listCustomers(null, null)
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));
        Map<Long, Employee> empMap = employeeMapper.selectList(null)
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));

        List<Map<String, Object>> out = new ArrayList<>();
        for (CustomerComplaint c : list) {
            Customer cust = custMap.get(c.getCustomerId());
            Employee emp = c.getResponsibleEmployeeId() != null ? empMap.get(c.getResponsibleEmployeeId()) : null;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("complaintNo", c.getComplaintNo());
            m.put("customerId", c.getCustomerId());
            m.put("customerName", cust != null ? cust.getCustomerName() : "");
            m.put("customerPhone", cust != null ? cust.getPhone() : "");
            m.put("bizType", c.getBizType());
            m.put("bizId", c.getBizId());
            m.put("severity", c.getSeverity());
            m.put("title", c.getTitle());
            m.put("description", c.getDescription());
            m.put("responsibleEmployeeId", c.getResponsibleEmployeeId());
            m.put("responsibleEmployeeName", emp != null ? emp.getFullName() : null);
            m.put("rectificationTaskId", c.getRectificationTaskId());
            m.put("status", c.getStatus());
            m.put("resolutionNotes", c.getResolutionNotes());
            m.put("compensationAmount", c.getCompensationAmount());
            m.put("customerSatisfied", c.getCustomerSatisfied());
            m.put("resolvedAt", c.getResolvedAt());
            m.put("createdAt", c.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    @Transactional
    public Map<String, Object> createComplaint(CreateComplaintReq req) {
        Customer customer = customerService.getCustomer(req.getCustomerId());
        CustomerComplaint c = new CustomerComplaint();
        c.setComplaintNo("CMP-" + LocalDate.now().toString().replace("-", "") + "-" + (1000 + new Random().nextInt(9000)));
        c.setCustomerId(customer.getId());
        c.setBizType(StringUtils.hasText(req.getBizType()) ? req.getBizType() : "HOME_ORDER");
        c.setBizId(req.getBizId());
        c.setSeverity(StringUtils.hasText(req.getSeverity()) ? req.getSeverity() : "MEDIUM");
        c.setTitle(req.getTitle());
        c.setDescription(req.getDescription());
        c.setResponsibleEmployeeId(req.getResponsibleEmployeeId());
        c.setHandlerUserId(SecurityContextHelper.getUserId());
        c.setStatus("OPEN");
        c.setCompensationAmount(BigDecimal.ZERO);
        complaintMapper.insert(c);

        ServiceTask rectTask = null;
        if (Boolean.TRUE.equals(req.getSpawnRectificationTask())) {
            UnifiedTaskService.CreateTaskCmd cmd = new UnifiedTaskService.CreateTaskCmd();
            cmd.setSourceType(TaskSourceType.QUALITY_RECTIFICATION);
            cmd.setSourceId(c.getId());
            cmd.setTitle("【投诉返工】" + c.getTitle() + " - " + customer.getCustomerName());
            cmd.setCustomerId(customer.getId());
            cmd.setAddress(StringUtils.hasText(req.getAddress()) ? req.getAddress() : "客户服务地址（见客户档案）");
            cmd.setScheduledDate(LocalDate.now());
            cmd.setStartTime(LocalTime.of(15, 0));
            cmd.setEndTime(LocalTime.of(17, 0));
            cmd.setChecklistItems(List.of(
                    new UnifiedTaskService.ChecklistSeed("投诉处理", c.getDescription()),
                    new UnifiedTaskService.ChecklistSeed("客户回访确认", "现场整改并拍照确认客户满意")
            ));
            rectTask = taskService.createTask(cmd);
            if (req.getResponsibleEmployeeId() != null
                    && !taskService.hasScheduleConflict(req.getResponsibleEmployeeId(), cmd.getScheduledDate(), cmd.getStartTime(), cmd.getEndTime())) {
                UnifiedTaskService.AssignmentInput ai = new UnifiedTaskService.AssignmentInput();
                ai.setEmployeeId(req.getResponsibleEmployeeId());
                ai.setAssignedArea("投诉整改");
                ai.setIsLeader(true);
                taskService.assignEmployees(rectTask.getId(), List.of(ai));
            }
            c.setRectificationTaskId(rectTask.getId());
            c.setStatus("INVESTIGATING");
            complaintMapper.updateById(c);
        }

        auditLogService.record("QUALITY", "CREATE_COMPLAINT", "COMPLAINT", c.getId(),
                "登记投诉工单 " + c.getComplaintNo() + " (" + c.getSeverity() + "): " + c.getTitle());

        notificationService.sendToTenantAdmins(
                "COMPLAINT",
                "新客户投诉工单：" + c.getTitle(),
                String.format("客户「%s」发起 %s 级别投诉（%s）：%s",
                        customer.getCustomerName(), c.getSeverity(), c.getComplaintNo(), c.getDescription()),
                "COMPLAINT",
                c.getId());

        if (req.getResponsibleEmployeeId() != null) {
            notificationService.sendToEmployee(
                    req.getResponsibleEmployeeId(),
                    "COMPLAINT",
                    "客户投诉与整改通知",
                    "您有一条关联投诉工单「" + c.getTitle() + "」，请及时配合主管跟进整改。",
                    "COMPLAINT",
                    c.getId());
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("complaint", c);
        out.put("rectificationTask", rectTask);
        return out;
    }

    @Transactional
    public CustomerComplaint updateComplaintStatus(Long id, ResolveComplaintReq req) {
        CustomerComplaint c = complaintMapper.selectById(id);
        if (c == null) throw new BizException(ErrorCode.NOT_FOUND, "投诉工单不存在");
        if (StringUtils.hasText(req.getStatus())) c.setStatus(req.getStatus());
        if (req.getResolutionNotes() != null) c.setResolutionNotes(req.getResolutionNotes());
        if (req.getCompensationAmount() != null) c.setCompensationAmount(req.getCompensationAmount());
        if (req.getCustomerSatisfied() != null) c.setCustomerSatisfied(req.getCustomerSatisfied() ? 1 : 0);
        if ("RESOLVED".equals(c.getStatus()) || "CLOSED".equals(c.getStatus())) {
            c.setResolvedAt(LocalDateTime.now());
        }
        complaintMapper.updateById(c);
        auditLogService.record("QUALITY", "UPDATE_COMPLAINT", "COMPLAINT", id,
                "投诉状态变更为 " + c.getStatus() + "，赔付 ¥" + c.getCompensationAmount());
        return c;
    }

    @Data
    public static class CreateComplaintReq {
        private Long customerId;
        private String bizType; // HOME_ORDER, COMMERCIAL_PROJECT
        private Long bizId;
        private String severity; // LOW, MEDIUM, HIGH, CRITICAL
        private String title;
        private String description;
        private Long responsibleEmployeeId;
        private Boolean spawnRectificationTask;
        private String address;
    }

    @Data
    public static class ResolveComplaintReq {
        private String status; // INVESTIGATING, RESOLVED, CLOSED
        private String resolutionNotes;
        private BigDecimal compensationAmount;
        private Boolean customerSatisfied;
    }
}
