package com.cityclean.commercial.controller;

import com.cityclean.commercial.entity.CommercialMonthlyBill;
import com.cityclean.commercial.service.CommercialBillingService;
import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.security.feature.RequireFeature;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/commercial/bills")
@RequireFeature(FeatureCode.COMMERCIAL_CLEANING)
@RequiredArgsConstructor
public class CommercialBillingController {

    private final CommercialBillingService billingService;

    @GetMapping
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) String billMonth,
                                                  @RequestParam(required = false) Long projectId) {
        return Result.ok(billingService.listBills(billMonth, projectId));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('commercial:manage') or hasAuthority('finance:manage')")
    public Result<Map<String, Object>> generate(@RequestParam(required = false) String billMonth,
                                                @RequestParam(required = false) Long projectId) {
        return Result.ok(billingService.generateMonthlyBills(billMonth, projectId));
    }

    @PostMapping("/{id}/issue")
    @PreAuthorize("hasAuthority('finance:manage') or hasAuthority('commercial:manage')")
    public Result<CommercialMonthlyBill> issue(@PathVariable Long id) {
        return Result.ok(billingService.issueBill(id));
    }

    @PostMapping("/{id}/payments")
    @PreAuthorize("hasAuthority('finance:manage')")
    public Result<CommercialMonthlyBill> pay(@PathVariable Long id,
                                             @RequestBody CommercialBillingService.PaymentReq req) {
        return Result.ok(billingService.recordBillPayment(id, req));
    }
}
