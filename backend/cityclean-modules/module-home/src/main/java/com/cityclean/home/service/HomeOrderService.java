package com.cityclean.home.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.enums.OrderStatus;
import com.cityclean.common.enums.TaskSourceType;
import com.cityclean.common.enums.TaskStatus;
import com.cityclean.common.event.TaskStatusChangedEvent;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.entity.ServiceLocation;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.home.entity.*;
import com.cityclean.home.mapper.*;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import com.cityclean.task.entity.AttendanceRecord;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.entity.TaskAssignment;
import com.cityclean.task.mapper.AttendanceRecordMapper;
import com.cityclean.task.mapper.ServiceTaskMapper;
import com.cityclean.task.mapper.TaskAssignmentMapper;
import com.cityclean.task.service.UnifiedTaskService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HomeOrderService {

    private final CleaningServiceMapper serviceMapper;
    private final HomeOrderMapper orderMapper;
    private final HomeOrderItemMapper orderItemMapper;
    private final OrderStatusLogMapper statusLogMapper;
    private final OrderChangeRecordMapper changeRecordMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final SalaryRecordMapper salaryRecordMapper;
    private final CustomerService customerService;
    private final UnifiedTaskService taskService;
    private final ServiceTaskMapper taskMapper;
    private final TaskAssignmentMapper assignmentMapper;
    private final AttendanceRecordMapper attendanceMapper;
    private final EmployeeMapper employeeMapper;
    private final ObjectMapper objectMapper;
    private final AuditLogService auditLogService;

    public List<CleaningService> listServices() {
        return serviceMapper.selectList(new LambdaQueryWrapper<CleaningService>().orderByAsc(CleaningService::getId));
    }

    public CleaningService createService(CleaningService req) {
        if (!StringUtils.hasText(req.getServiceCode())) {
            req.setServiceCode("SVC-" + (System.currentTimeMillis() % 100000));
        }
        if (req.getBookable() == null) req.setBookable(1);
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("ACTIVE");
        if (req.getRequiredStaff() == null) req.setRequiredStaff(1);
        if (req.getEstimatedHours() == null) req.setEstimatedHours(new BigDecimal("2.00"));
        serviceMapper.insert(req);
        return req;
    }

    public List<Map<String, Object>> listOrders(String status, LocalDate date) {
        LambdaQueryWrapper<HomeOrder> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(HomeOrder::getOrderStatus, status);
        if (date != null) qw.eq(HomeOrder::getScheduledDate, date);
        List<HomeOrder> orders = orderMapper.selectList(qw.orderByDesc(HomeOrder::getId));
        return enrichOrders(orders);
    }

    public Map<String, Object> getOrderDetail(Long orderId) {
        HomeOrder order = getOrderOrThrow(orderId);
        Map<String, Object> row = enrichOrders(List.of(order)).get(0);
        row.put("items", orderItemMapper.selectList(new LambdaQueryWrapper<HomeOrderItem>().eq(HomeOrderItem::getOrderId, orderId)));
        row.put("statusLogs", statusLogMapper.selectList(new LambdaQueryWrapper<OrderStatusLog>()
                .eq(OrderStatusLog::getOrderId, orderId).orderByDesc(OrderStatusLog::getId)));
        row.put("changes", changeRecordMapper.selectList(new LambdaQueryWrapper<OrderChangeRecord>()
                .eq(OrderChangeRecord::getOrderId, orderId).orderByDesc(OrderChangeRecord::getId)));
        row.put("payments", paymentRecordMapper.selectList(new LambdaQueryWrapper<PaymentRecord>()
                .eq(PaymentRecord::getBizType, "HOME_ORDER")
                .eq(PaymentRecord::getBizId, orderId)
                .orderByDesc(PaymentRecord::getId)));
        row.put("tasks", taskService.listTasksBySource(TaskSourceType.HOME_ORDER, orderId));
        row.put("salaries", salaryRecordMapper.selectList(new LambdaQueryWrapper<SalaryRecord>()
                .eq(SalaryRecord::getBizType, "HOME_ORDER")
                .eq(SalaryRecord::getBizId, orderId)));
        return row;
    }

    @Transactional
    public Map<String, Object> createBooking(CreateOrderReq req) {
        Customer customer = customerService.getCustomer(req.getCustomerId());
        ServiceLocation location = customerService.getLocation(req.getLocationId());
        CleaningService svc = serviceMapper.selectById(req.getServiceId());
        if (svc == null) throw new BizException(ErrorCode.NOT_FOUND, "保洁服务项目不存在");

        BigDecimal area = req.getAreaSqm() != null ? req.getAreaSqm() :
                (location.getAreaSqm() != null ? location.getAreaSqm() : new BigDecimal("80"));
        LocalTime start = req.getStartTime() != null ? req.getStartTime() : LocalTime.of(9, 0);
        LocalTime end = req.getEndTime() != null ? req.getEndTime()
                : start.plusMinutes(svc.getEstimatedHours().multiply(BigDecimal.valueOf(60)).longValue());

        BigDecimal qty = switch (svc.getPricingMode()) {
            case "PER_SQM" -> area;
            case "HOURLY" -> BigDecimal.valueOf(Math.max(1.0, Duration.between(start, end).toMinutes() / 60.0))
                    .setScale(2, RoundingMode.HALF_UP);
            default -> BigDecimal.ONE;
        };
        BigDecimal quoted = svc.getBasePrice().multiply(qty).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discount = req.getDiscountAmount() != null ? req.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal payable = quoted.subtract(discount).max(BigDecimal.ZERO);

        HomeOrder order = new HomeOrder();
        order.setOrderNo("HO-" + LocalDate.now().toString().replace("-", "") + "-" + (10000 + new Random().nextInt(90000)));
        order.setCustomerId(customer.getId());
        order.setLocationId(location.getId());
        order.setServiceId(svc.getId());
        order.setScheduledDate(req.getScheduledDate() != null ? req.getScheduledDate() : LocalDate.now());
        order.setStartTime(start);
        order.setEndTime(end);
        order.setAreaSqm(area);
        order.setRequiredStaff(req.getRequiredStaff() != null ? req.getRequiredStaff() : svc.getRequiredStaff());
        order.setSpecialRequirements(req.getSpecialRequirements());
        order.setQuotedAmount(quoted);
        order.setDiscountAmount(discount);
        order.setPayableAmount(payable);
        order.setPaidAmount(BigDecimal.ZERO);
        order.setRefundedAmount(BigDecimal.ZERO);
        order.setOrderStatus(OrderStatus.PENDING_CONFIRM.name());
        order.setCreatedByUserId(SecurityContextHelper.getUserId());
        order.setVersion(0);
        orderMapper.insert(order);

        HomeOrderItem item = new HomeOrderItem();
        item.setOrderId(order.getId());
        item.setItemName(svc.getServiceName());
        item.setPricingMode(svc.getPricingMode());
        item.setUnitPrice(svc.getBasePrice());
        item.setQuantity(qty);
        item.setSubtotalAmount(quoted);
        item.setIsAddon(0);
        orderItemMapper.insert(item);

        logStatus(order.getId(), null, OrderStatus.PENDING_CONFIRM.name(), "创建家庭保洁预约单");
        return getOrderDetail(order.getId());
    }

    @Transactional
    public Map<String, Object> confirmBooking(Long orderId, String remark) {
        HomeOrder order = getOrderOrThrow(orderId);
        transition(order, OrderStatus.PENDING_QUOTE, StringUtils.hasText(remark) ? remark : "客服确认客户预约，进入报价");
        return getOrderDetail(orderId);
    }

    @Transactional
    public Map<String, Object> quoteOrder(Long orderId, BigDecimal quotedAmount, BigDecimal discountAmount, boolean skipPrepay, String remark) {
        HomeOrder order = getOrderOrThrow(orderId);
        if (quotedAmount != null) order.setQuotedAmount(quotedAmount);
        if (discountAmount != null) order.setDiscountAmount(discountAmount);
        order.setPayableAmount(order.getQuotedAmount().subtract(order.getDiscountAmount()).max(BigDecimal.ZERO));

        OrderStatus target = skipPrepay ? OrderStatus.PENDING_DISPATCH : OrderStatus.PENDING_PAYMENT;
        transition(order, target, StringUtils.hasText(remark) ? remark : "完成订单报价，应付 ¥" + order.getPayableAmount());
        return getOrderDetail(orderId);
    }

    /**
     * Append-only manual payment ledger entry. Advances PENDING_PAYMENT -> PENDING_DISPATCH.
     */
    @Transactional
    public Map<String, Object> recordPayment(Long orderId, BigDecimal amount, String paymentMethod, String referenceNo, String remark) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "收款金额必须大于 0");
        }
        HomeOrder order = getOrderOrThrow(orderId);

        PaymentRecord rec = new PaymentRecord();
        rec.setBizType("HOME_ORDER");
        rec.setBizId(orderId);
        rec.setRecordType("PAYMENT");
        rec.setAmount(amount);
        rec.setPaymentMethod(StringUtils.hasText(paymentMethod) ? paymentMethod : "WECHAT_TRANSFER");
        rec.setReferenceNo(referenceNo);
        rec.setRemark(remark);
        rec.setOperatorUserId(SecurityContextHelper.getUserId());
        paymentRecordMapper.insert(rec);

        order.setPaidAmount(order.getPaidAmount().add(amount));
        orderMapper.updateById(order);

        if (OrderStatus.PENDING_PAYMENT.name().equals(order.getOrderStatus())) {
            transition(order, OrderStatus.PENDING_DISPATCH, "已登记收款 ¥" + amount + "，流转至待派单");
        }
        auditLogService.record("FINANCE", "RECORD_PAYMENT", "HOME_ORDER", orderId, "收款 ¥" + amount);
        return getOrderDetail(orderId);
    }

    /**
     * Dispatches the order into the Unified Task Center (supports multi-cleaner area assignments + conflict checks).
     */
    @Transactional
    public Map<String, Object> dispatchOrder(Long orderId, List<UnifiedTaskService.AssignmentInput> assignments) {
        HomeOrder order = getOrderOrThrow(orderId);
        OrderStatus current = OrderStatus.valueOf(order.getOrderStatus());
        if (current != OrderStatus.PENDING_DISPATCH && current != OrderStatus.DISPATCHED) {
            throw new BizException(ErrorCode.CONFLICT, "当前订单状态不允许派单: " + current.getLabel());
        }
        ServiceLocation loc = customerService.getLocation(order.getLocationId());
        Customer customer = customerService.getCustomer(order.getCustomerId());
        CleaningService svc = serviceMapper.selectById(order.getServiceId());

        List<ServiceTask> existingTasks = taskMapper.selectList(new LambdaQueryWrapper<ServiceTask>()
                .eq(ServiceTask::getSourceType, TaskSourceType.HOME_ORDER.name())
                .eq(ServiceTask::getSourceId, orderId));

        if (existingTasks.isEmpty()) {
            UnifiedTaskService.CreateTaskCmd cmd = new UnifiedTaskService.CreateTaskCmd();
            cmd.setSourceType(TaskSourceType.HOME_ORDER);
            cmd.setSourceId(orderId);
            cmd.setTitle(svc.getServiceName() + " - " + customer.getCustomerName());
            cmd.setCustomerId(customer.getId());
            cmd.setAddress(loc.getAddress());
            cmd.setLatitude(loc.getLatitude());
            cmd.setLongitude(loc.getLongitude());
            cmd.setGeofenceRadiusMeters(200);
            cmd.setScheduledDate(order.getScheduledDate());
            cmd.setStartTime(order.getStartTime());
            cmd.setEndTime(order.getEndTime());
            cmd.setChecklistItems(parseDefaultChecklist(svc.getDefaultChecklistJson()));
            cmd.setInitialAssignments(assignments);
            taskService.createTask(cmd);
        } else {
            taskService.assignEmployees(existingTasks.get(0).getId(), assignments);
        }

        if (current == OrderStatus.PENDING_DISPATCH) {
            transition(order, OrderStatus.DISPATCHED, "已派单至统一任务中心，共 " + assignments.size() + " 名保洁员");
        }
        return getOrderDetail(orderId);
    }

    @Transactional
    public Map<String, Object> rescheduleOrder(Long orderId, LocalDate newDate, LocalTime newStart, LocalTime newEnd, String reason) {
        HomeOrder order = getOrderOrThrow(orderId);
        String oldSlot = order.getScheduledDate() + " " + order.getStartTime() + "-" + order.getEndTime();
        order.setScheduledDate(newDate);
        order.setStartTime(newStart);
        order.setEndTime(newEnd);
        orderMapper.updateById(order);

        OrderChangeRecord chg = new OrderChangeRecord();
        chg.setOrderId(orderId);
        chg.setChangeType("RESCHEDULE");
        chg.setDetail("改期: " + oldSlot + " -> " + newDate + " " + newStart + "-" + newEnd + " (" + reason + ")");
        chg.setAmountDelta(BigDecimal.ZERO);
        chg.setOperatorUserId(SecurityContextHelper.getUserId());
        changeRecordMapper.insert(chg);

        auditLogService.record("HOME", "RESCHEDULE", "HOME_ORDER", orderId, chg.getDetail());
        return getOrderDetail(orderId);
    }

    @Transactional
    public Map<String, Object> addOrderAddon(Long orderId, String itemName, BigDecimal unitPrice, BigDecimal quantity) {
        HomeOrder order = getOrderOrThrow(orderId);
        BigDecimal qty = quantity != null ? quantity : BigDecimal.ONE;
        BigDecimal sub = unitPrice.multiply(qty).setScale(2, RoundingMode.HALF_UP);

        HomeOrderItem item = new HomeOrderItem();
        item.setOrderId(orderId);
        item.setItemName(itemName);
        item.setPricingMode("FIXED");
        item.setUnitPrice(unitPrice);
        item.setQuantity(qty);
        item.setSubtotalAmount(sub);
        item.setIsAddon(1);
        orderItemMapper.insert(item);

        order.setQuotedAmount(order.getQuotedAmount().add(sub));
        order.setPayableAmount(order.getPayableAmount().add(sub));
        orderMapper.updateById(order);

        OrderChangeRecord chg = new OrderChangeRecord();
        chg.setOrderId(orderId);
        chg.setChangeType("ADDON");
        chg.setDetail("客户临时加项: " + itemName + " x" + qty);
        chg.setAmountDelta(sub);
        chg.setOperatorUserId(SecurityContextHelper.getUserId());
        changeRecordMapper.insert(chg);

        return getOrderDetail(orderId);
    }

    @Transactional
    public Map<String, Object> cancelOrRefund(Long orderId, BigDecimal refundAmount, String reason) {
        HomeOrder order = getOrderOrThrow(orderId);
        boolean isRefund = refundAmount != null && refundAmount.compareTo(BigDecimal.ZERO) > 0;
        if (isRefund) {
            PaymentRecord rec = new PaymentRecord();
            rec.setBizType("HOME_ORDER");
            rec.setBizId(orderId);
            rec.setRecordType("REFUND");
            rec.setAmount(refundAmount.negate());
            rec.setPaymentMethod("REFUND");
            rec.setRemark("订单退款: " + reason);
            rec.setOperatorUserId(SecurityContextHelper.getUserId());
            paymentRecordMapper.insert(rec);

            order.setRefundedAmount(order.getRefundedAmount().add(refundAmount));
            orderMapper.updateById(order);
        }

        OrderChangeRecord chg = new OrderChangeRecord();
        chg.setOrderId(orderId);
        chg.setChangeType(isRefund ? "REFUND" : "CANCEL");
        chg.setDetail((isRefund ? "退款 ¥" + refundAmount + "：" : "取消订单：") + reason);
        chg.setAmountDelta(isRefund ? refundAmount.negate() : BigDecimal.ZERO);
        chg.setOperatorUserId(SecurityContextHelper.getUserId());
        changeRecordMapper.insert(chg);

        OrderStatus target = isRefund ? OrderStatus.REFUNDED : OrderStatus.CANCELLED;
        transition(order, target, chg.getDetail());
        return getOrderDetail(orderId);
    }

    @Transactional
    public Map<String, Object> customerFeedback(Long orderId, Integer rating, String feedback) {
        HomeOrder order = getOrderOrThrow(orderId);
        order.setCustomerRating(rating);
        order.setCustomerFeedback(feedback);
        orderMapper.updateById(order);
        return getOrderDetail(orderId);
    }

    /**
     * Auto-calculates preview wages for all assigned cleaners of this order.
     */
    public List<Map<String, Object>> previewSettlement(Long orderId) {
        HomeOrder order = getOrderOrThrow(orderId);
        List<ServiceTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ServiceTask>()
                .eq(ServiceTask::getSourceType, TaskSourceType.HOME_ORDER.name())
                .eq(ServiceTask::getSourceId, orderId));
        if (tasks.isEmpty()) return List.of();
        Long taskId = tasks.get(0).getId();

        List<TaskAssignment> assigns = assignmentMapper.selectList(
                new LambdaQueryWrapper<TaskAssignment>().eq(TaskAssignment::getTaskId, taskId));
        List<AttendanceRecord> atts = attendanceMapper.selectList(
                new LambdaQueryWrapper<AttendanceRecord>().eq(AttendanceRecord::getTaskId, taskId));
        Map<Long, AttendanceRecord> attByEmp = atts.stream()
                .collect(Collectors.toMap(AttendanceRecord::getEmployeeId, a -> a, (a, b) -> b));

        BigDecimal defaultHours = BigDecimal.valueOf(Math.max(1.0,
                Duration.between(order.getStartTime(), order.getEndTime()).toMinutes() / 60.0))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal splitOrderAmount = assigns.isEmpty() ? BigDecimal.ZERO
                : order.getPayableAmount().divide(BigDecimal.valueOf(assigns.size()), 2, RoundingMode.HALF_UP);

        List<Map<String, Object>> preview = new ArrayList<>();
        for (TaskAssignment a : assigns) {
            Employee emp = employeeMapper.selectById(a.getEmployeeId());
            if (emp == null) continue;
            AttendanceRecord att = attByEmp.get(emp.getId());
            BigDecimal hours = (att != null && att.getWorkMinutes() != null && att.getWorkMinutes() > 0)
                    ? BigDecimal.valueOf(att.getWorkMinutes() / 60.0).setScale(2, RoundingMode.HALF_UP)
                    : defaultHours;
            BigDecimal baseWage = emp.getHourlyRate().multiply(hours).setScale(2, RoundingMode.HALF_UP);
            BigDecimal commission = splitOrderAmount.multiply(emp.getPieceCommissionRate())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            BigDecimal total = baseWage.add(commission);

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("employeeId", emp.getId());
            m.put("employeeName", emp.getFullName());
            m.put("assignedArea", a.getAssignedArea());
            m.put("workHours", hours);
            m.put("hourlyRate", emp.getHourlyRate());
            m.put("commissionRate", emp.getPieceCommissionRate());
            m.put("baseWage", baseWage);
            m.put("commissionAmount", commission);
            m.put("totalAmount", total);
            preview.add(m);
        }
        return preview;
    }

    @Transactional
    public Map<String, Object> settleOrder(Long orderId) {
        HomeOrder order = getOrderOrThrow(orderId);
        List<Map<String, Object>> preview = previewSettlement(orderId);

        for (Map<String, Object> row : preview) {
            SalaryRecord sr = new SalaryRecord();
            sr.setEmployeeId((Long) row.get("employeeId"));
            sr.setBizType("HOME_ORDER");
            sr.setBizId(orderId);
            sr.setWorkHours((BigDecimal) row.get("workHours"));
            sr.setBaseWage((BigDecimal) row.get("baseWage"));
            sr.setCommissionAmount((BigDecimal) row.get("commissionAmount"));
            sr.setTotalAmount((BigDecimal) row.get("totalAmount"));
            sr.setSettlementStatus("SETTLED");
            sr.setRemark("家庭订单 " + order.getOrderNo() + " 结算 (" + row.get("assignedArea") + ")");
            salaryRecordMapper.insert(sr);
        }

        transition(order, OrderStatus.SETTLED, "财务结算完成，已生成 " + preview.size() + " 条员工薪资记录");
        auditLogService.record("FINANCE", "SETTLE_HOME_ORDER", "HOME_ORDER", orderId, "订单结算归档");
        return getOrderDetail(orderId);
    }

    /**
     * Decoupled modular monolith callback: keeps HomeOrder synchronized with Unified Task Center progress.
     */
    @EventListener
    public void onTaskStatusChanged(TaskStatusChangedEvent event) {
        if (event.getSourceType() != TaskSourceType.HOME_ORDER) {
            return;
        }
        HomeOrder order = orderMapper.selectById(event.getSourceId());
        if (order == null) return;
        OrderStatus current = OrderStatus.valueOf(order.getOrderStatus());
        OrderStatus target = switch (event.getNewStatus()) {
            case ACCEPTED -> OrderStatus.PENDING_SERVICE;
            case IN_PROGRESS -> OrderStatus.IN_SERVICE;
            case SUBMITTED -> OrderStatus.PENDING_ACCEPTANCE;
            case COMPLETED -> OrderStatus.COMPLETED;
            case REJECTED -> OrderStatus.IN_SERVICE;
            case PENDING_ASSIGN -> OrderStatus.PENDING_DISPATCH;
            default -> null;
        };
        if (target != null && target != current && current.canTransitionTo(target)) {
            transition(order, target, "任务联动: " + event.getRemark());
        }
    }

    public List<PaymentRecord> listPayments() {
        return paymentRecordMapper.selectList(new LambdaQueryWrapper<PaymentRecord>().orderByDesc(PaymentRecord::getId));
    }

    public List<SalaryRecord> listSalaries() {
        return salaryRecordMapper.selectList(new LambdaQueryWrapper<SalaryRecord>().orderByDesc(SalaryRecord::getId));
    }

    private void transition(HomeOrder order, OrderStatus target, String remark) {
        OrderStatus current = OrderStatus.valueOf(order.getOrderStatus());
        if (!current.canTransitionTo(target)) {
            throw new BizException(ErrorCode.CONFLICT,
                    "非法状态流转：" + current.getLabel() + " -> " + target.getLabel());
        }
        order.setOrderStatus(target.name());
        orderMapper.updateById(order);
        logStatus(order.getId(), current.name(), target.name(), remark);
    }

    private void logStatus(Long orderId, String from, String to, String remark) {
        LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
        OrderStatusLog log = new OrderStatusLog();
        log.setOrderId(orderId);
        log.setFromStatus(from);
        log.setToStatus(to);
        log.setOperatorUserId(user != null ? user.getUserId() : 0L);
        log.setOperatorName(user != null ? user.getRealName() : "SYSTEM");
        log.setRemark(remark);
        statusLogMapper.insert(log);
    }

    private HomeOrder getOrderOrThrow(Long id) {
        HomeOrder o = orderMapper.selectById(id);
        if (o == null) throw new BizException(ErrorCode.NOT_FOUND, "家庭保洁订单不存在");
        return o;
    }

    private List<UnifiedTaskService.ChecklistSeed> parseDefaultChecklist(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of(
                    new UnifiedTaskService.ChecklistSeed("客厅", "地面清扫与拖洗"),
                    new UnifiedTaskService.ChecklistSeed("厨房", "台面油污擦拭与水槽清洁"),
                    new UnifiedTaskService.ChecklistSeed("卫生间", "马桶与洗手台消毒")
            );
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of(new UnifiedTaskService.ChecklistSeed("通用区域", "按标准完成清洁并拍照"));
        }
    }

    private List<Map<String, Object>> enrichOrders(List<HomeOrder> orders) {
        if (orders.isEmpty()) return List.of();
        Map<Long, Customer> custMap = customerService.listCustomers(null, null)
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));
        Map<Long, ServiceLocation> locMap = customerService.listLocations(null)
                .stream().collect(Collectors.toMap(ServiceLocation::getId, l -> l));
        Map<Long, CleaningService> svcMap = listServices()
                .stream().collect(Collectors.toMap(CleaningService::getId, s -> s));

        List<Map<String, Object>> out = new ArrayList<>();
        for (HomeOrder o : orders) {
            Customer c = custMap.get(o.getCustomerId());
            ServiceLocation l = locMap.get(o.getLocationId());
            CleaningService s = svcMap.get(o.getServiceId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("orderNo", o.getOrderNo());
            m.put("customerId", o.getCustomerId());
            m.put("customerName", c != null ? c.getCustomerName() : "");
            m.put("customerPhone", c != null ? c.getPhone() : "");
            m.put("locationId", o.getLocationId());
            m.put("address", l != null ? l.getAddress() : "");
            m.put("serviceId", o.getServiceId());
            m.put("serviceName", s != null ? s.getServiceName() : "");
            m.put("scheduledDate", o.getScheduledDate());
            m.put("startTime", o.getStartTime());
            m.put("endTime", o.getEndTime());
            m.put("areaSqm", o.getAreaSqm());
            m.put("requiredStaff", o.getRequiredStaff());
            m.put("specialRequirements", o.getSpecialRequirements());
            m.put("quotedAmount", o.getQuotedAmount());
            m.put("discountAmount", o.getDiscountAmount());
            m.put("payableAmount", o.getPayableAmount());
            m.put("paidAmount", o.getPaidAmount());
            m.put("refundedAmount", o.getRefundedAmount());
            m.put("orderStatus", o.getOrderStatus());
            m.put("orderStatusLabel", OrderStatus.valueOf(o.getOrderStatus()).getLabel());
            m.put("customerRating", o.getCustomerRating());
            m.put("customerFeedback", o.getCustomerFeedback());
            m.put("createdAt", o.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    @Data
    public static class CreateOrderReq {
        private Long customerId;
        private Long locationId;
        private Long serviceId;
        private LocalDate scheduledDate;
        private LocalTime startTime;
        private LocalTime endTime;
        private BigDecimal areaSqm;
        private Integer requiredStaff;
        private String specialRequirements;
        private BigDecimal discountAmount;
    }
}
