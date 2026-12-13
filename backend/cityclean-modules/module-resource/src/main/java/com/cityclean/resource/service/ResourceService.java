package com.cityclean.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.enums.TaskSourceType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.infra.audit.AuditLogService;
import com.cityclean.infra.notification.NotificationService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.resource.entity.*;
import com.cityclean.resource.mapper.*;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.task.entity.ServiceTask;
import com.cityclean.task.service.UnifiedTaskService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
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

@Service
@RequiredArgsConstructor
public class ResourceService {

    private final InventoryItemMapper itemMapper;
    private final StockTransactionMapper stockTxMapper;
    private final EquipmentMapper equipmentMapper;
    private final EquipmentLogMapper equipmentLogMapper;
    private final ExpenseRecordMapper expenseMapper;
    private final EmployeeMapper employeeMapper;
    private final UnifiedTaskService taskService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    // ==================== Inventory Consumables ====================

    public List<Map<String, Object>> listInventory(String category, Boolean lowStockOnly) {
        LambdaQueryWrapper<InventoryItem> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(category)) qw.eq(InventoryItem::getCategory, category);
        List<InventoryItem> items = itemMapper.selectList(qw.orderByAsc(InventoryItem::getId));
        List<Map<String, Object>> out = new ArrayList<>();
        for (InventoryItem it : items) {
            boolean low = it.getCurrentStock().compareTo(it.getMinStock()) <= 0;
            if (Boolean.TRUE.equals(lowStockOnly) && !low) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", it.getId());
            m.put("itemCode", it.getItemCode());
            m.put("itemName", it.getItemName());
            m.put("category", it.getCategory());
            m.put("unit", it.getUnit());
            m.put("unitCost", it.getUnitCost());
            m.put("currentStock", it.getCurrentStock());
            m.put("minStock", it.getMinStock());
            m.put("storageLocation", it.getStorageLocation());
            m.put("status", it.getStatus());
            m.put("lowStock", low);
            out.add(m);
        }
        return out;
    }

    public InventoryItem createInventoryItem(InventoryItem req) {
        if (!StringUtils.hasText(req.getItemCode())) {
            req.setItemCode("MAT-" + (1000 + new Random().nextInt(9000)));
        }
        if (!StringUtils.hasText(req.getCategory())) req.setCategory("CLEANER");
        if (!StringUtils.hasText(req.getUnit())) req.setUnit("瓶");
        if (req.getUnitCost() == null) req.setUnitCost(BigDecimal.ZERO);
        if (req.getCurrentStock() == null) req.setCurrentStock(BigDecimal.ZERO);
        if (req.getMinStock() == null) req.setMinStock(new BigDecimal("10"));
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("ACTIVE");
        itemMapper.insert(req);
        return req;
    }

    @Transactional
    public StockTransaction recordStockTransaction(StockTxReq req) {
        InventoryItem item = itemMapper.selectById(req.getItemId());
        if (item == null) throw new BizException(ErrorCode.NOT_FOUND, "耗材物品不存在");
        if (req.getQuantity() == null || req.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数量必须大于 0");
        }
        String txType = StringUtils.hasText(req.getTxType()) ? req.getTxType().toUpperCase() : "OUT";
        BigDecimal unitCost = req.getUnitCost() != null ? req.getUnitCost() : item.getUnitCost();
        BigDecimal totalCost = unitCost.multiply(req.getQuantity()).setScale(2, RoundingMode.HALF_UP);

        BigDecimal nextStock;
        switch (txType) {
            case "IN" -> {
                nextStock = item.getCurrentStock().add(req.getQuantity());
                if (req.getUnitCost() != null && req.getUnitCost().compareTo(BigDecimal.ZERO) > 0) {
                    item.setUnitCost(req.getUnitCost());
                }
            }
            case "OUT" -> {
                if (item.getCurrentStock().compareTo(req.getQuantity()) < 0) {
                    throw new BizException(ErrorCode.CONFLICT,
                            String.format("库存不足：「%s」当前库存 %s %s，无法出库 %s %s",
                                    item.getItemName(), item.getCurrentStock(), item.getUnit(), req.getQuantity(), item.getUnit()));
                }
                nextStock = item.getCurrentStock().subtract(req.getQuantity());
            }
            case "ADJUST" -> nextStock = req.getQuantity();
            default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的出入库类型: " + txType);
        }

        item.setCurrentStock(nextStock);
        itemMapper.updateById(item);

        StockTransaction tx = new StockTransaction();
        tx.setItemId(item.getId());
        tx.setTxType(txType);
        tx.setQuantity(req.getQuantity());
        tx.setUnitCost(unitCost);
        tx.setTotalCost(totalCost);
        tx.setProjectId(req.getProjectId());
        tx.setEmployeeId(req.getEmployeeId());
        tx.setReferenceNo(StringUtils.hasText(req.getReferenceNo()) ? req.getReferenceNo() : ("STK-" + System.currentTimeMillis() % 1000000));
        tx.setRemark(req.getRemark());
        tx.setOperatorUserId(SecurityContextHelper.getUserId());
        stockTxMapper.insert(tx);

        auditLogService.record("RESOURCE", "STOCK_" + txType, "INVENTORY_ITEM", item.getId(),
                item.getItemName() + " " + txType + " " + req.getQuantity() + item.getUnit() + " (余 " + nextStock + ")");

        // Trigger async RabbitMQ low-stock warning
        if (nextStock.compareTo(item.getMinStock()) <= 0) {
            notificationService.sendToTenantAdmins(
                    "LOW_STOCK",
                    "耗材库存预警：" + item.getItemName(),
                    String.format("「%s」（%s）当前剩余库存 %s %s，已低于安全预警阈值 %s %s，请及时补货采购。",
                            item.getItemName(), item.getItemCode(), nextStock, item.getUnit(), item.getMinStock(), item.getUnit()),
                    "INVENTORY_ITEM",
                    item.getId());
        }
        return tx;
    }

    public List<Map<String, Object>> listStockTransactions(Long itemId, Long projectId) {
        LambdaQueryWrapper<StockTransaction> qw = new LambdaQueryWrapper<>();
        if (itemId != null) qw.eq(StockTransaction::getItemId, itemId);
        if (projectId != null) qw.eq(StockTransaction::getProjectId, projectId);
        List<StockTransaction> txs = stockTxMapper.selectList(qw.orderByDesc(StockTransaction::getId).last("LIMIT 100"));
        Map<Long, InventoryItem> itemMap = itemMapper.selectList(null).stream().collect(Collectors.toMap(InventoryItem::getId, i -> i));
        Map<Long, Employee> empMap = employeeMapper.selectList(null).stream().collect(Collectors.toMap(Employee::getId, e -> e));

        List<Map<String, Object>> out = new ArrayList<>();
        for (StockTransaction tx : txs) {
            InventoryItem it = itemMap.get(tx.getItemId());
            Employee emp = tx.getEmployeeId() != null ? empMap.get(tx.getEmployeeId()) : null;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", tx.getId());
            m.put("itemId", tx.getItemId());
            m.put("itemName", it != null ? it.getItemName() : "");
            m.put("unit", it != null ? it.getUnit() : "");
            m.put("txType", tx.getTxType());
            m.put("quantity", tx.getQuantity());
            m.put("unitCost", tx.getUnitCost());
            m.put("totalCost", tx.getTotalCost());
            m.put("projectId", tx.getProjectId());
            m.put("employeeId", tx.getEmployeeId());
            m.put("employeeName", emp != null ? emp.getFullName() : "");
            m.put("referenceNo", tx.getReferenceNo());
            m.put("remark", tx.getRemark());
            m.put("createdAt", tx.getCreatedAt());
            out.add(m);
        }
        return out;
    }

    // ==================== Equipment Checkout / Return / Repair ====================

    public List<Map<String, Object>> listEquipment(String status) {
        LambdaQueryWrapper<Equipment> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) qw.eq(Equipment::getStatus, status);
        List<Equipment> list = equipmentMapper.selectList(qw.orderByDesc(Equipment::getId));
        Map<Long, Employee> empMap = employeeMapper.selectList(null).stream().collect(Collectors.toMap(Employee::getId, e -> e));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Equipment eq : list) {
            Employee holder = eq.getCurrentHolderEmployeeId() != null ? empMap.get(eq.getCurrentHolderEmployeeId()) : null;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", eq.getId());
            m.put("assetCode", eq.getAssetCode());
            m.put("equipmentName", eq.getEquipmentName());
            m.put("model", eq.getModel());
            m.put("purchaseDate", eq.getPurchaseDate());
            m.put("purchaseCost", eq.getPurchaseCost());
            m.put("currentHolderEmployeeId", eq.getCurrentHolderEmployeeId());
            m.put("currentHolderName", holder != null ? holder.getFullName() : null);
            m.put("currentProjectId", eq.getCurrentProjectId());
            m.put("status", eq.getStatus());
            m.put("lastMaintenanceDate", eq.getLastMaintenanceDate());
            m.put("nextMaintenanceDate", eq.getNextMaintenanceDate());
            out.add(m);
        }
        return out;
    }

    public Equipment createEquipment(Equipment req) {
        if (!StringUtils.hasText(req.getAssetCode())) {
            req.setAssetCode("EQ-" + (1000 + new Random().nextInt(9000)));
        }
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("AVAILABLE");
        if (req.getPurchaseDate() == null) req.setPurchaseDate(LocalDate.now());
        if (req.getPurchaseCost() == null) req.setPurchaseCost(BigDecimal.ZERO);
        equipmentMapper.insert(req);
        return req;
    }

    @Transactional
    public Equipment checkoutEquipment(Long equipmentId, Long employeeId, Long projectId, String notes) {
        Equipment eq = getEquipmentOrThrow(equipmentId);
        if (!"AVAILABLE".equals(eq.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "设备当前状态不可领用: " + eq.getStatus());
        }
        eq.setStatus("IN_USE");
        eq.setCurrentHolderEmployeeId(employeeId);
        eq.setCurrentProjectId(projectId);
        equipmentMapper.updateById(eq);

        logEquipment(equipmentId, "CHECKOUT", employeeId, projectId, null, BigDecimal.ZERO, notes);
        return eq;
    }

    @Transactional
    public Equipment returnEquipment(Long equipmentId, String notes) {
        Equipment eq = getEquipmentOrThrow(equipmentId);
        if (!"IN_USE".equals(eq.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "设备当前并非借用中状态");
        }
        Long prevHolder = eq.getCurrentHolderEmployeeId();
        Long prevProj = eq.getCurrentProjectId();
        eq.setStatus("AVAILABLE");
        eq.setCurrentHolderEmployeeId(null);
        eq.setCurrentProjectId(null);
        equipmentMapper.updateById(eq);

        logEquipment(equipmentId, "RETURN", prevHolder, prevProj, null, BigDecimal.ZERO, notes);
        return eq;
    }

    /**
     * Reporting an equipment repair sets status=MAINTENANCE, spawns an EQUIPMENT_MAINTENANCE task
     * in the Unified Task Center, and fires a RabbitMQ alert!
     */
    @Transactional
    public Map<String, Object> reportRepair(Long equipmentId, String notes, Long assigneeEmployeeId) {
        Equipment eq = getEquipmentOrThrow(equipmentId);
        eq.setStatus("MAINTENANCE");
        equipmentMapper.updateById(eq);

        UnifiedTaskService.CreateTaskCmd cmd = new UnifiedTaskService.CreateTaskCmd();
        cmd.setSourceType(TaskSourceType.EQUIPMENT_MAINTENANCE);
        cmd.setSourceId(eq.getId());
        cmd.setTitle("【设备维保】" + eq.getEquipmentName() + " (" + eq.getAssetCode() + ")");
        cmd.setProjectId(eq.getCurrentProjectId());
        cmd.setAddress("公司仓库 / 维保站");
        cmd.setScheduledDate(LocalDate.now());
        cmd.setStartTime(LocalTime.of(14, 0));
        cmd.setEndTime(LocalTime.of(17, 0));
        cmd.setChecklistItems(List.of(
                new UnifiedTaskService.ChecklistSeed("故障排查", StringUtils.hasText(notes) ? notes : "设备异常检测与维修"),
                new UnifiedTaskService.ChecklistSeed("验收试机", "维修后通电试机并拍照留存")
        ));
        if (assigneeEmployeeId != null) {
            UnifiedTaskService.AssignmentInput ai = new UnifiedTaskService.AssignmentInput();
            ai.setEmployeeId(assigneeEmployeeId);
            ai.setAssignedArea("设备维修");
            ai.setIsLeader(true);
            cmd.setInitialAssignments(List.of(ai));
        }
        ServiceTask maintTask = taskService.createTask(cmd);

        EquipmentLog log = logEquipment(equipmentId, "REPAIR_REPORT", assigneeEmployeeId,
                eq.getCurrentProjectId(), maintTask.getId(), BigDecimal.ZERO, notes);

        notificationService.sendToTenantAdmins(
                "SYSTEM",
                "设备报修通知：" + eq.getEquipmentName(),
                String.format("资产 %s 已报修进入维保状态（%s），已自动生成维保任务 %s。",
                        eq.getAssetCode(), notes != null ? notes : "常规故障", maintTask.getTaskNo()),
                "EQUIPMENT",
                eq.getId());

        return Map.of("equipment", eq, "maintenanceTask", maintTask, "log", log);
    }

    @Transactional
    public Equipment completeMaintenance(Long equipmentId, BigDecimal repairCost, String notes) {
        Equipment eq = getEquipmentOrThrow(equipmentId);
        eq.setStatus("AVAILABLE");
        eq.setLastMaintenanceDate(LocalDate.now());
        eq.setNextMaintenanceDate(LocalDate.now().plusMonths(3));
        equipmentMapper.updateById(eq);

        BigDecimal cost = repairCost != null ? repairCost : BigDecimal.ZERO;
        logEquipment(equipmentId, "MAINTENANCE_DONE", eq.getCurrentHolderEmployeeId(), eq.getCurrentProjectId(), null, cost, notes);

        if (cost.compareTo(BigDecimal.ZERO) > 0) {
            ExpenseRecord exp = new ExpenseRecord();
            exp.setProjectId(eq.getCurrentProjectId());
            exp.setCategory("EQUIPMENT");
            exp.setAmount(cost);
            exp.setExpenseDate(LocalDate.now());
            exp.setRemark("设备维修费用：" + eq.getEquipmentName() + " (" + eq.getAssetCode() + ")");
            exp.setOperatorUserId(SecurityContextHelper.getUserId());
            expenseMapper.insert(exp);
        }
        return eq;
    }

    public List<EquipmentLog> listEquipmentLogs(Long equipmentId) {
        LambdaQueryWrapper<EquipmentLog> qw = new LambdaQueryWrapper<>();
        if (equipmentId != null) qw.eq(EquipmentLog::getEquipmentId, equipmentId);
        return equipmentLogMapper.selectList(qw.orderByDesc(EquipmentLog::getId).last("LIMIT 100"));
    }

    // ==================== Project Expenses & Cost Attribution ====================

    public ExpenseRecord createExpense(ExpenseRecord req) {
        if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "支出金额必须大于 0");
        }
        if (!StringUtils.hasText(req.getCategory())) req.setCategory("OTHER");
        if (req.getExpenseDate() == null) req.setExpenseDate(LocalDate.now());
        req.setOperatorUserId(SecurityContextHelper.getUserId());
        expenseMapper.insert(req);
        return req;
    }

    public List<ExpenseRecord> listExpenses(Long projectId) {
        LambdaQueryWrapper<ExpenseRecord> qw = new LambdaQueryWrapper<>();
        if (projectId != null) qw.eq(ExpenseRecord::getProjectId, projectId);
        return expenseMapper.selectList(qw.orderByDesc(ExpenseRecord::getExpenseDate).orderByDesc(ExpenseRecord::getId));
    }

    /**
     * Used by module-commercial to compute real project material costs for a given month.
     */
    public BigDecimal sumMaterialCostForProject(Long projectId, YearMonth month) {
        LocalDateTime start = month.atDay(1).atStartOfDay();
        LocalDateTime end = month.atEndOfMonth().atTime(23, 59, 59);
        List<StockTransaction> txs = stockTxMapper.selectList(new LambdaQueryWrapper<StockTransaction>()
                .eq(StockTransaction::getProjectId, projectId)
                .eq(StockTransaction::getTxType, "OUT")
                .ge(StockTransaction::getCreatedAt, start)
                .le(StockTransaction::getCreatedAt, end));
        return txs.stream()
                .map(StockTransaction::getTotalCost)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Used by module-commercial to compute real other project expenses for a given month.
     */
    public BigDecimal sumOtherExpenseForProject(Long projectId, YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        List<ExpenseRecord> list = expenseMapper.selectList(new LambdaQueryWrapper<ExpenseRecord>()
                .eq(ExpenseRecord::getProjectId, projectId)
                .ge(ExpenseRecord::getExpenseDate, start)
                .le(ExpenseRecord::getExpenseDate, end));
        return list.stream()
                .map(ExpenseRecord::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private Equipment getEquipmentOrThrow(Long id) {
        Equipment eq = equipmentMapper.selectById(id);
        if (eq == null) throw new BizException(ErrorCode.NOT_FOUND, "设备档案不存在");
        return eq;
    }

    private EquipmentLog logEquipment(Long eqId, String action, Long empId, Long projId, Long taskId, BigDecimal cost, String notes) {
        EquipmentLog log = new EquipmentLog();
        log.setEquipmentId(eqId);
        log.setActionType(action);
        log.setEmployeeId(empId);
        log.setProjectId(projId);
        log.setMaintenanceTaskId(taskId);
        log.setCostAmount(cost);
        log.setNotes(notes);
        log.setOperatorUserId(SecurityContextHelper.getUserId());
        equipmentLogMapper.insert(log);
        return log;
    }

    @Data
    public static class StockTxReq {
        private Long itemId;
        private String txType; // IN, OUT, ADJUST
        private BigDecimal quantity;
        private BigDecimal unitCost;
        private Long projectId;
        private Long employeeId;
        private String referenceNo;
        private String remark;
    }
}
