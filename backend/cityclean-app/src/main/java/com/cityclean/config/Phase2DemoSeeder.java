package com.cityclean.config;

import com.cityclean.commercial.service.CommercialBillingService;
import com.cityclean.commercial.service.CommercialService;
import com.cityclean.commercial.service.ComplaintService;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.service.OrganizationService;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.resource.entity.Equipment;
import com.cityclean.resource.entity.ExpenseRecord;
import com.cityclean.resource.entity.InventoryItem;
import com.cityclean.resource.service.ResourceService;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Idempotent Phase 2 seeder: populates consumables, low-stock warning, equipment checkout,
 * customer complaint ticket, project material/expense costs, and current month commercial bill
 * for demo tenant hongda-clean (safe to run on existing databases).
 */
@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class Phase2DemoSeeder implements CommandLineRunner {

    @Value("${cityclean.seed.enabled:true}")
    private boolean seedEnabled;

    private final PlatformTenantService platformTenantService;
    private final OrganizationService orgService;
    private final CustomerService customerService;
    private final CommercialService commercialService;
    private final CommercialBillingService billingService;
    private final ComplaintService complaintService;
    private final ResourceService resourceService;

    @Override
    public void run(String... args) {
        if (!seedEnabled) return;
        Tenant hongda = platformTenantService.findByCode("hongda-clean");
        if (hongda == null) return;

        TenantContextHolder.runWithTenant(hongda.getId(), () -> {
            if (!resourceService.listInventory(null, null).isEmpty()) {
                return;
            }
            log.info("Seeding Phase 2 demo data for hongda-clean (inventory, equipment, complaints, monthly bill)");

            List<Employee> emps = orgService.listEmployees(null, null, null, null);
            Long liId = emps.stream().filter(e -> "13800138001".equals(e.getPhone())).map(Employee::getId).findFirst().orElse(null);
            Long wangId = emps.stream().filter(e -> "13800138002".equals(e.getPhone())).map(Employee::getId).findFirst().orElse(null);

            List<Map<String, Object>> projects = commercialService.listProjects(null);
            Long projId = projects.isEmpty() ? null : (Long) projects.get(0).get("id");

            // 1. Consumables & project stock-out + low stock alert trigger
            InventoryItem marbleCleaner = new InventoryItem();
            marbleCleaner.setItemCode("MAT-001");
            marbleCleaner.setItemName("中性大理石地面清洁剂（5L桶）");
            marbleCleaner.setCategory("CLEANER");
            marbleCleaner.setUnit("桶");
            marbleCleaner.setUnitCost(new BigDecimal("120.00"));
            marbleCleaner.setCurrentStock(new BigDecimal("35"));
            marbleCleaner.setMinStock(new BigDecimal("10"));
            marbleCleaner.setStorageLocation("总仓 A区-01");
            resourceService.createInventoryItem(marbleCleaner);

            InventoryItem disinfectant = new InventoryItem();
            disinfectant.setItemCode("MAT-002");
            disinfectant.setItemName("医用级 84 消毒液（2L）");
            disinfectant.setCategory("DISINFECTANT");
            disinfectant.setUnit("瓶");
            disinfectant.setUnitCost(new BigDecimal("28.00"));
            disinfectant.setCurrentStock(new BigDecimal("14"));
            disinfectant.setMinStock(new BigDecimal("10"));
            disinfectant.setStorageLocation("总仓 A区-02");
            resourceService.createInventoryItem(disinfectant);

            InventoryItem towels = new InventoryItem();
            towels.setItemCode("MAT-003");
            towels.setItemName("超细纤维色标清洁抹布（10条装）");
            towels.setCategory("CONSUMABLE");
            towels.setUnit("包");
            towels.setUnitCost(new BigDecimal("45.00"));
            towels.setCurrentStock(new BigDecimal("60"));
            towels.setMinStock(new BigDecimal("15"));
            towels.setStorageLocation("总仓 B区-03");
            resourceService.createInventoryItem(towels);

            // Stock OUT attributed to commercial project (contributes real material cost to monthly bill!)
            ResourceService.StockTxReq tx1 = new ResourceService.StockTxReq();
            tx1.setItemId(marbleCleaner.getId());
            tx1.setTxType("OUT");
            tx1.setQuantity(new BigDecimal("12"));
            tx1.setProjectId(projId);
            tx1.setEmployeeId(wangId);
            tx1.setRemark("星辰总部大楼本月大厅清洁剂领用");
            resourceService.recordStockTransaction(tx1);

            // Stock OUT pushing disinfectant below min_stock -> triggers RabbitMQ LOW_STOCK notification!
            ResourceService.StockTxReq tx2 = new ResourceService.StockTxReq();
            tx2.setItemId(disinfectant.getId());
            tx2.setTxType("OUT");
            tx2.setQuantity(new BigDecimal("8"));
            tx2.setProjectId(projId);
            tx2.setEmployeeId(liId);
            tx2.setRemark("卫生间每日消杀耗材出库");
            resourceService.recordStockTransaction(tx2);

            // 2. Equipment assets + checkout
            Equipment scrubber = new Equipment();
            scrubber.setAssetCode("EQ-SC-01");
            scrubber.setEquipmentName("德国凯驰手推式洗地机");
            scrubber.setModel("Kärcher BD 50/50 C");
            scrubber.setPurchaseDate(LocalDate.now().minusMonths(6));
            scrubber.setPurchaseCost(new BigDecimal("16800.00"));
            scrubber.setNextMaintenanceDate(LocalDate.now().plusMonths(2));
            resourceService.createEquipment(scrubber);
            if (wangId != null) {
                resourceService.checkoutEquipment(scrubber.getId(), wangId, projId, "星辰总部 1F 大厅驻场使用");
            }

            Equipment vacuum = new Equipment();
            vacuum.setAssetCode("EQ-VC-02");
            vacuum.setEquipmentName("商业静音干湿两用吸尘器");
            vacuum.setModel("Kärcher NT 30/1");
            vacuum.setPurchaseDate(LocalDate.now().minusMonths(4));
            vacuum.setPurchaseCost(new BigDecimal("4200.00"));
            vacuum.setNextMaintenanceDate(LocalDate.now().plusMonths(3));
            resourceService.createEquipment(vacuum);

            // 3. Project operating expense
            if (projId != null) {
                ExpenseRecord exp = new ExpenseRecord();
                exp.setProjectId(projId);
                exp.setCategory("OTHER");
                exp.setAmount(new BigDecimal("1800.00"));
                exp.setExpenseDate(LocalDate.now());
                exp.setRemark("星辰项目高空玻璃幕墙外协辅助吊篮费");
                resourceService.createExpense(exp);

                // 4. Generate current month commercial auto-bill
                billingService.generateMonthlyBills(YearMonth.now().toString(), projId);
            }

            // 5. Sample customer complaint ticket
            List<Customer> homeCusts = customerService.listCustomers("HOME", null);
            if (!homeCusts.isEmpty()) {
                ComplaintService.CreateComplaintReq cmp = new ComplaintService.CreateComplaintReq();
                cmp.setCustomerId(homeCusts.get(0).getId());
                cmp.setBizType("HOME_ORDER");
                cmp.setSeverity("HIGH");
                cmp.setTitle("厨房抽油烟机边角油污残留反馈");
                cmp.setDescription("客户反馈油烟机底部滤网边缘仍有少量油渍未擦净，希望安排免费复洁。");
                cmp.setResponsibleEmployeeId(liId);
                cmp.setSpawnRectificationTask(true);
                cmp.setAddress("上海市浦东新区花园石桥路28弄2号1501");
                complaintService.createComplaint(cmp);
            }
        });
    }
}
