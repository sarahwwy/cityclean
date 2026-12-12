package com.cityclean.home.controller;

import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.home.entity.CleaningService;
import com.cityclean.home.entity.PaymentRecord;
import com.cityclean.home.entity.SalaryRecord;
import com.cityclean.home.service.HomeOrderService;
import com.cityclean.security.feature.RequireFeature;
import com.cityclean.task.service.UnifiedTaskService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant")
@RequiredArgsConstructor
public class HomeController {

    private final HomeOrderService homeOrderService;

    @GetMapping("/home/services")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    public Result<List<CleaningService>> listServices() {
        return Result.ok(homeOrderService.listServices());
    }

    @PostMapping("/home/services")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:service:manage') or hasAuthority('home:manage')")
    public Result<CleaningService> createService(@RequestBody CleaningService req) {
        return Result.ok(homeOrderService.createService(req));
    }

    @GetMapping("/home/orders")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    public Result<List<Map<String, Object>>> listOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(homeOrderService.listOrders(status, date));
    }

    @GetMapping("/home/orders/{id}")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(homeOrderService.getOrderDetail(id));
    }

    @PostMapping("/home/orders")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:manage')")
    public Result<Map<String, Object>> create(@RequestBody HomeOrderService.CreateOrderReq req) {
        return Result.ok(homeOrderService.createBooking(req));
    }

    @PostMapping("/home/orders/{id}/confirm")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:manage')")
    public Result<Map<String, Object>> confirm(@PathVariable Long id, @RequestBody(required = false) RemarkReq req) {
        return Result.ok(homeOrderService.confirmBooking(id, req != null ? req.getRemark() : null));
    }

    @PostMapping("/home/orders/{id}/quote")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:manage')")
    public Result<Map<String, Object>> quote(@PathVariable Long id, @RequestBody QuoteReq req) {
        return Result.ok(homeOrderService.quoteOrder(id, req.getQuotedAmount(), req.getDiscountAmount(),
                Boolean.TRUE.equals(req.getSkipPrepay()), req.getRemark()));
    }

    @PostMapping("/home/orders/{id}/payments")
    @RequireFeature(FeatureCode.FINANCE)
    @PreAuthorize("hasAuthority('finance:manage') or hasAuthority('home:manage')")
    public Result<Map<String, Object>> recordPayment(@PathVariable Long id, @RequestBody PaymentReq req) {
        return Result.ok(homeOrderService.recordPayment(id, req.getAmount(), req.getPaymentMethod(),
                req.getReferenceNo(), req.getRemark()));
    }

    @PostMapping("/home/orders/{id}/dispatch")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('task:dispatch') or hasAuthority('home:manage')")
    public Result<Map<String, Object>> dispatch(@PathVariable Long id,
                                                @RequestBody List<UnifiedTaskService.AssignmentInput> assignments) {
        return Result.ok(homeOrderService.dispatchOrder(id, assignments));
    }

    @PostMapping("/home/orders/{id}/reschedule")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:manage')")
    public Result<Map<String, Object>> reschedule(@PathVariable Long id, @RequestBody RescheduleReq req) {
        return Result.ok(homeOrderService.rescheduleOrder(id, req.getScheduledDate(), req.getStartTime(),
                req.getEndTime(), req.getReason()));
    }

    @PostMapping("/home/orders/{id}/addons")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:manage')")
    public Result<Map<String, Object>> addAddon(@PathVariable Long id, @RequestBody AddonReq req) {
        return Result.ok(homeOrderService.addOrderAddon(id, req.getItemName(), req.getUnitPrice(), req.getQuantity()));
    }

    @PostMapping("/home/orders/{id}/cancel-refund")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    @PreAuthorize("hasAuthority('home:manage') or hasAuthority('finance:manage')")
    public Result<Map<String, Object>> cancelOrRefund(@PathVariable Long id, @RequestBody CancelRefundReq req) {
        return Result.ok(homeOrderService.cancelOrRefund(id, req.getRefundAmount(), req.getReason()));
    }

    @PostMapping("/home/orders/{id}/feedback")
    @RequireFeature(FeatureCode.HOME_CLEANING)
    public Result<Map<String, Object>> feedback(@PathVariable Long id, @RequestBody FeedbackReq req) {
        return Result.ok(homeOrderService.customerFeedback(id, req.getRating(), req.getFeedback()));
    }

    @GetMapping("/home/orders/{id}/settlement-preview")
    @RequireFeature(FeatureCode.FINANCE)
    public Result<List<Map<String, Object>>> previewSettlement(@PathVariable Long id) {
        return Result.ok(homeOrderService.previewSettlement(id));
    }

    @PostMapping("/home/orders/{id}/settle")
    @RequireFeature(FeatureCode.FINANCE)
    @PreAuthorize("hasAuthority('finance:manage')")
    public Result<Map<String, Object>> settle(@PathVariable Long id) {
        return Result.ok(homeOrderService.settleOrder(id));
    }

    @GetMapping("/finance/payments")
    @RequireFeature(FeatureCode.FINANCE)
    public Result<List<PaymentRecord>> listPayments() {
        return Result.ok(homeOrderService.listPayments());
    }

    @GetMapping("/finance/salaries")
    @RequireFeature(FeatureCode.FINANCE)
    public Result<List<SalaryRecord>> listSalaries() {
        return Result.ok(homeOrderService.listSalaries());
    }

    @Data
    public static class RemarkReq {
        private String remark;
    }

    @Data
    public static class QuoteReq {
        private BigDecimal quotedAmount;
        private BigDecimal discountAmount;
        private Boolean skipPrepay;
        private String remark;
    }

    @Data
    public static class PaymentReq {
        private BigDecimal amount;
        private String paymentMethod;
        private String referenceNo;
        private String remark;
    }

    @Data
    public static class RescheduleReq {
        private LocalDate scheduledDate;
        private LocalTime startTime;
        private LocalTime endTime;
        private String reason;
    }

    @Data
    public static class AddonReq {
        private String itemName;
        private BigDecimal unitPrice;
        private BigDecimal quantity;
    }

    @Data
    public static class CancelRefundReq {
        private BigDecimal refundAmount;
        private String reason;
    }

    @Data
    public static class FeedbackReq {
        private Integer rating;
        private String feedback;
    }
}
