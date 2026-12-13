package com.cityclean.resource.controller;

import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.resource.entity.*;
import com.cityclean.resource.service.ResourceService;
import com.cityclean.security.feature.RequireFeature;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/resources")
@RequireFeature(FeatureCode.WORKFORCE)
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceService resourceService;

    @GetMapping("/inventory")
    public Result<List<Map<String, Object>>> listInventory(@RequestParam(required = false) String category,
                                                           @RequestParam(required = false) Boolean lowStockOnly) {
        return Result.ok(resourceService.listInventory(category, lowStockOnly));
    }

    @PostMapping("/inventory")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<InventoryItem> createInventory(@RequestBody InventoryItem item) {
        return Result.ok(resourceService.createInventoryItem(item));
    }

    @GetMapping("/stock-transactions")
    public Result<List<Map<String, Object>>> listStockTx(@RequestParam(required = false) Long itemId,
                                                         @RequestParam(required = false) Long projectId) {
        return Result.ok(resourceService.listStockTransactions(itemId, projectId));
    }

    @PostMapping("/stock-transactions")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<StockTransaction> createStockTx(@RequestBody ResourceService.StockTxReq req) {
        return Result.ok(resourceService.recordStockTransaction(req));
    }

    @GetMapping("/equipment")
    public Result<List<Map<String, Object>>> listEquipment(@RequestParam(required = false) String status) {
        return Result.ok(resourceService.listEquipment(status));
    }

    @PostMapping("/equipment")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<Equipment> createEquipment(@RequestBody Equipment eq) {
        return Result.ok(resourceService.createEquipment(eq));
    }

    @PostMapping("/equipment/{id}/checkout")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<Equipment> checkout(@PathVariable Long id, @RequestBody CheckoutReq req) {
        return Result.ok(resourceService.checkoutEquipment(id, req.getEmployeeId(), req.getProjectId(), req.getNotes()));
    }

    @PostMapping("/equipment/{id}/return")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<Equipment> returnEq(@PathVariable Long id, @RequestBody(required = false) NotesReq req) {
        return Result.ok(resourceService.returnEquipment(id, req != null ? req.getNotes() : null));
    }

    @PostMapping("/equipment/{id}/repair")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<Map<String, Object>> reportRepair(@PathVariable Long id, @RequestBody RepairReq req) {
        return Result.ok(resourceService.reportRepair(id, req.getNotes(), req.getAssigneeEmployeeId()));
    }

    @PostMapping("/equipment/{id}/maintenance-done")
    @PreAuthorize("hasAuthority('resource:manage')")
    public Result<Equipment> completeMaintenance(@PathVariable Long id, @RequestBody MaintenanceDoneReq req) {
        return Result.ok(resourceService.completeMaintenance(id, req.getRepairCost(), req.getNotes()));
    }

    @GetMapping("/equipment/{id}/logs")
    public Result<List<EquipmentLog>> equipmentLogs(@PathVariable Long id) {
        return Result.ok(resourceService.listEquipmentLogs(id));
    }

    @GetMapping("/expenses")
    public Result<List<ExpenseRecord>> listExpenses(@RequestParam(required = false) Long projectId) {
        return Result.ok(resourceService.listExpenses(projectId));
    }

    @PostMapping("/expenses")
    @PreAuthorize("hasAuthority('resource:manage') or hasAuthority('finance:manage')")
    public Result<ExpenseRecord> createExpense(@RequestBody ExpenseRecord req) {
        return Result.ok(resourceService.createExpense(req));
    }

    @Data
    public static class CheckoutReq {
        private Long employeeId;
        private Long projectId;
        private String notes;
    }

    @Data
    public static class NotesReq {
        private String notes;
    }

    @Data
    public static class RepairReq {
        private String notes;
        private Long assigneeEmployeeId;
    }

    @Data
    public static class MaintenanceDoneReq {
        private BigDecimal repairCost;
        private String notes;
    }
}
