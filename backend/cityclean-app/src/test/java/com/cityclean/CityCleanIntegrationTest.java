package com.cityclean;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CityCleanIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginTenant(String tenantCode, String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/tenant/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tenantCode", tenantCode,
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.path("data").path("token").asText();
    }

    private String loginPlatform() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/platform/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "platform_admin",
                                "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.path("data").path("token").asText();
    }

    @Test
    @Order(1)
    void verifyMultiTenantIsolationAndPackageFeatureGating() throws Exception {
        String platformToken = loginPlatform();
        String blueSkyToken = loginTenant("blue-sky", "admin", "Admin@123");
        String hongdaToken = loginTenant("hongda-clean", "admin", "Admin@123");

        // 1. Platform Admin can list all tenants; Tenant Admin is forbidden from /api/v1/platform/**
        mockMvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        mockMvc.perform(get("/api/v1/platform/tenants")
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isForbidden());

        // 2. Package Feature Gate: blue-sky (BASIC) cannot access Commercial endpoints; hongda-clean (ENTERPRISE) can
        mockMvc.perform(get("/api/v1/tenant/commercial/contracts")
                        .header("Authorization", "Bearer " + blueSkyToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4031));

        mockMvc.perform(get("/api/v1/tenant/commercial/contracts")
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isOk());

        // 3. Cross-Tenant IDOR Isolation: create customer in blue-sky, verify hongda-clean cannot read it by ID
        MvcResult createRes = mockMvc.perform(post("/api/v1/tenant/customers")
                        .header("Authorization", "Bearer " + blueSkyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerType", "HOME",
                                "customerName", "隔离测试客户A",
                                "phone", "13500001111"))))
                .andExpect(status().isOk())
                .andReturn();
        long blueSkyCustomerId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // Tenant B tries to fetch Tenant A's customer ID -> must fail with 404 (filtered out by tenant_id)
        mockMvc.perform(get("/api/v1/tenant/customers/" + blueSkyCustomerId)
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @Order(2)
    void verifyResidentialLifecycleConflictGpsAndSettlement() throws Exception {
        String adminToken = loginTenant("hongda-clean", "admin", "Admin@123");
        String liToken = loginTenant("hongda-clean", "13800138001", "Admin@123");

        // Fetch customer, location, service, employees from hongda-clean
        JsonNode customers = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/customers?type=HOME")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long custId = customers.get(0).path("id").asLong();

        JsonNode locs = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/customers/" + custId + "/locations")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long locId = locs.get(0).path("id").asLong();
        double locLat = locs.get(0).path("latitude").asDouble();
        double locLng = locs.get(0).path("longitude").asDouble();

        JsonNode svcs = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/home/services")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long svcId = svcs.get(0).path("id").asLong();

        JsonNode emps = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/org/employees")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long liEmpId = -1L;
        long wangEmpId = -1L;
        for (JsonNode e : emps) {
            if ("13800138001".equals(e.path("phone").asText())) liEmpId = e.path("id").asLong();
            if ("13800138002".equals(e.path("phone").asText())) wangEmpId = e.path("id").asLong();
        }
        assertThat(liEmpId).isPositive();
        assertThat(wangEmpId).isPositive();

        // Create Order on tomorrow 10:00-12:00
        LocalDate testDate = LocalDate.now().plusDays(120 + (System.currentTimeMillis() % 400));
        MvcResult orderRes = mockMvc.perform(post("/api/v1/tenant/home/orders")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", custId,
                                "locationId", locId,
                                "serviceId", svcId,
                                "scheduledDate", testDate.toString(),
                                "startTime", "10:00:00",
                                "endTime", "12:00:00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PENDING_CONFIRM"))
                .andReturn();
        long orderId = objectMapper.readTree(orderRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Confirm -> Quote -> Pay -> Dispatch (2 cleaners)
        mockMvc.perform(post("/api/v1/tenant/home/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PENDING_QUOTE"));

        mockMvc.perform(post("/api/v1/tenant/home/orders/" + orderId + "/quote")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "quotedAmount", 400, "discountAmount", 20, "skipPrepay", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PENDING_PAYMENT"));

        mockMvc.perform(post("/api/v1/tenant/home/orders/" + orderId + "/payments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 380, "paymentMethod", "WECHAT_TRANSFER", "referenceNo", "TEST-PAY-001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("PENDING_DISPATCH"));

        MvcResult dispRes = mockMvc.perform(post("/api/v1/tenant/home/orders/" + orderId + "/dispatch")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(
                                Map.of("employeeId", liEmpId, "assignedArea", "厨房卫生间", "isLeader", true),
                                Map.of("employeeId", wangEmpId, "assignedArea", "客厅卧室", "isLeader", false)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("DISPATCHED"))
                .andReturn();
        long taskId = objectMapper.readTree(dispRes.getResponse().getContentAsString())
                .path("data").path("tasks").get(0).path("id").asLong();

        // Schedule Conflict Test: create overlapping order on same day 11:00-13:00 and assign liEmpId -> 409 CONFLICT
        MvcResult conflictOrderRes = mockMvc.perform(post("/api/v1/tenant/home/orders")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", custId, "locationId", locId, "serviceId", svcId,
                                "scheduledDate", testDate.toString(), "startTime", "11:00:00", "endTime", "13:00:00"))))
                .andExpect(status().isOk()).andReturn();
        long conflictOrderId = objectMapper.readTree(conflictOrderRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        mockMvc.perform(post("/api/v1/tenant/home/orders/" + conflictOrderId + "/confirm").header("Authorization", "Bearer " + adminToken));
        mockMvc.perform(post("/api/v1/tenant/home/orders/" + conflictOrderId + "/quote")
                .header("Authorization", "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("quotedAmount", 200, "discountAmount", 0, "skipPrepay", true))));

        mockMvc.perform(post("/api/v1/tenant/home/orders/" + conflictOrderId + "/dispatch")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(
                                Map.of("employeeId", liEmpId, "assignedArea", "全屋", "isLeader", true)))))
                .andExpect(status().isConflict());

        // GPS Geofence Test: far away without exceptionReason -> 400 BAD_REQUEST
        mockMvc.perform(post("/api/v1/mp/tasks/" + taskId + "/check-in")
                        .header("Authorization", "Bearer " + liToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", locLat + 0.02, "longitude", locLng + 0.02))))
                .andExpect(status().isBadRequest());

        // GPS Check-in within geofence -> NORMAL & advances order to IN_SERVICE
        mockMvc.perform(post("/api/v1/mp/tasks/" + taskId + "/check-in")
                        .header("Authorization", "Bearer " + liToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", locLat, "longitude", locLng))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("NORMAL"));

        // Complete on mobile -> PENDING_ACCEPTANCE -> Supervisor review -> COMPLETED -> Settle -> SETTLED
        mockMvc.perform(post("/api/v1/mp/tasks/" + taskId + "/complete")
                        .header("Authorization", "Bearer " + liToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("notes", "清洁全部完成", "latitude", locLat, "longitude", locLng))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tenant/tasks/" + taskId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approved", true, "comment", "非常干净"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tenant/home/orders/" + orderId + "/settle")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("SETTLED"))
                .andExpect(jsonPath("$.data.salaries.length()").value(2));
    }

    @Test
    @Order(3)
    void verifyCommercialIdempotentGenerationAndInspectionRectificationLoop() throws Exception {
        String adminToken = loginTenant("hongda-clean", "admin", "Admin@123");

        JsonNode projects = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/commercial/projects")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long projectId = projects.get(0).path("id").asLong();

        JsonNode sites = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/commercial/sites?projectId=" + projectId)
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long siteId = sites.get(0).path("id").asLong();

        // Idempotent generation: run twice for same date window -> second run generates 0 duplicates
        LocalDate futureStart = LocalDate.now().plusDays(25 + (int) (System.currentTimeMillis() % 60));
        mockMvc.perform(post("/api/v1/tenant/commercial/plans/generate-tasks?startDate=" + futureStart + "&days=2")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.generatedCount").value(2));

        mockMvc.perform(post("/api/v1/tenant/commercial/plans/generate-tasks?startDate=" + futureStart + "&days=2")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.generatedCount").value(0));

        // Failed inspection automatically spawns Rectification + QUALITY_RECTIFICATION task
        MvcResult inspRes = mockMvc.perform(post("/api/v1/tenant/commercial/inspections")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "projectId", projectId,
                                "siteId", siteId,
                                "score", 68,
                                "passed", false,
                                "issuesFound", "1F男卫生间洗手台有水渍未擦干"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rectification.status").value("OPEN"))
                .andExpect(jsonPath("$.data.rectification.rectificationTaskId").isNumber())
                .andReturn();

        long rectId = objectMapper.readTree(inspRes.getResponse().getContentAsString())
                .path("data").path("rectification").path("id").asLong();

        // Recheck and close rectification
        mockMvc.perform(post("/api/v1/tenant/commercial/rectifications/" + rectId + "/recheck")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("passed", true, "comment", "复检合格"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
    }

    @Test
    @Order(4)
    void verifyPhase2ComplaintsInventoryMonthlyBillingAndRabbitMqNotifications() throws Exception {
        String adminToken = loginTenant("hongda-clean", "admin", "Admin@123");
        String blueSkyToken = loginTenant("blue-sky", "admin", "Admin@123");

        JsonNode projects = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/commercial/projects")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long projectId = projects.get(0).path("id").asLong();

        JsonNode customers = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/customers?type=HOME")
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getContentAsString()).path("data");
        long custId = customers.get(0).path("id").asLong();

        // 1. Customer Complaint + auto rectification task + close
        MvcResult cmpRes = mockMvc.perform(post("/api/v1/tenant/complaints")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", custId,
                                "bizType", "HOME_ORDER",
                                "severity", "HIGH",
                                "title", "阶段二集成测试投诉",
                                "description", "客厅玻璃水痕未擦净",
                                "spawnRectificationTask", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.complaint.status").value("INVESTIGATING"))
                .andExpect(jsonPath("$.data.rectificationTask.id").isNumber())
                .andReturn();
        long cmpId = objectMapper.readTree(cmpRes.getResponse().getContentAsString()).path("data").path("complaint").path("id").asLong();

        mockMvc.perform(put("/api/v1/tenant/complaints/" + cmpId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "CLOSED",
                                "resolutionNotes", "已完成返工复洁并赠优惠券",
                                "compensationAmount", 30,
                                "customerSatisfied", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        // 2. Inventory create + project stock OUT (triggers low stock alert via RabbitMQ)
        MvcResult itemRes = mockMvc.perform(post("/api/v1/tenant/resources/inventory")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "itemName", "测试玻璃水",
                                "category", "CLEANER",
                                "unit", "瓶",
                                "unitCost", 50.0,
                                "currentStock", 10,
                                "minStock", 5))))
                .andExpect(status().isOk())
                .andReturn();
        long itemId = objectMapper.readTree(itemRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/tenant/resources/stock-transactions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "itemId", itemId,
                                "txType", "OUT",
                                "quantity", 6,
                                "projectId", projectId,
                                "remark", "测试项目耗材出库"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCost").value(300.0));

        // 3. Equipment create -> checkout -> return -> repair (spawns EQUIPMENT_MAINTENANCE task) -> maintenance done
        MvcResult eqRes = mockMvc.perform(post("/api/v1/tenant/resources/equipment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "equipmentName", "测试抛光机",
                                "model", "P-100",
                                "purchaseCost", 3500))))
                .andExpect(status().isOk())
                .andReturn();
        long eqId = objectMapper.readTree(eqRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/tenant/resources/equipment/" + eqId + "/repair")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("notes", "电机异响需要检修"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.equipment.status").value("MAINTENANCE"))
                .andExpect(jsonPath("$.data.maintenanceTask.sourceType").value("EQUIPMENT_MAINTENANCE"));

        mockMvc.perform(post("/api/v1/tenant/resources/equipment/" + eqId + "/maintenance-done")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("repairCost", 260, "notes", "更换碳刷"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"));

        // 4. Commercial Monthly Auto-Bill generation (recalculates real material + expense costs) & payment
        String testMonth = String.format("%d-%02d", 2030 + (int) ((System.currentTimeMillis() / 1000) % 60), 1 + (int) (System.currentTimeMillis() % 12));
        MvcResult billRes = mockMvc.perform(post("/api/v1/tenant/commercial/bills/generate?billMonth=" + testMonth + "&projectId=" + projectId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bills.length()").value(1))
                .andReturn();
        long billId = objectMapper.readTree(billRes.getResponse().getContentAsString())
                .path("data").path("bills").get(0).path("id").asLong();

        mockMvc.perform(post("/api/v1/tenant/commercial/bills/" + billId + "/issue")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.billStatus").value("ISSUED"));

        mockMvc.perform(post("/api/v1/tenant/commercial/bills/" + billId + "/payments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 50000,
                                "paymentMethod", "BANK_TRANSFER",
                                "referenceNo", "BANK-202611-001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.billStatus").value("PAID"));

        // 5. Verify RabbitMQ async notifications delivered to hongda-clean and strictly isolated from blue-sky
        Thread.sleep(600);
        MvcResult notifRes = mockMvc.perform(get("/api/v1/tenant/notifications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode hongdaNotifs = objectMapper.readTree(notifRes.getResponse().getContentAsString()).path("data");
        assertThat(hongdaNotifs.size()).isGreaterThanOrEqualTo(3);

        // Tenant isolation: blue-sky must NOT see hongda-clean's notifications
        MvcResult blueNotifRes = mockMvc.perform(get("/api/v1/tenant/notifications")
                        .header("Authorization", "Bearer " + blueSkyToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode blueNotifs = objectMapper.readTree(blueNotifRes.getResponse().getContentAsString()).path("data");
        for (JsonNode n : blueNotifs) {
            assertThat(n.path("title").asText()).doesNotContain("测试玻璃水");
            assertThat(n.path("title").asText()).doesNotContain("阶段二集成测试投诉");
        }
    }

    @Test
    @Order(5)
    void verifyPhase3QuotaHardEnforcementSupportTicketsAndPrometheus() throws Exception {
        String platformToken = loginPlatform();

        // 1. Prometheus endpoint exports custom CityClean SaaS metrics
        String promBody = mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(promBody).contains("cityclean_tenants_active");
        assertThat(promBody).contains("cityclean_quota_rejections_total");

        // 2. Register isolated test tenant (BASIC: 20 employees / 2048 MB)
        String code = "quota-test-" + (System.currentTimeMillis() % 100000);
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/tenant/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tenantCode", code,
                                "companyName", "配额压测保洁公司",
                                "contactName", "测试经理",
                                "contactPhone", "13900009999",
                                "businessMode", "HOME",
                                "packageCode", "BASIC",
                                "adminUsername", "admin",
                                "adminPassword", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode regData = objectMapper.readTree(regRes.getResponse().getContentAsString()).path("data");
        long tenantId = regData.path("tenant").path("id").asLong();
        String tenantToken = regData.path("token").asText();

        // 3. Platform Admin tightens quota to 1 employee & 0 MB storage via quota-addon
        mockMvc.perform(post("/api/v1/platform/tenants/" + tenantId + "/quota-addon")
                        .header("Authorization", "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "extraEmployees", -19,
                                "extraStorageMb", -2048))))
                .andExpect(status().isOk());

        // 4. First employee succeeds (1 / 1), second employee is HARD BLOCKED with 403 / code=4033
        mockMvc.perform(post("/api/v1/tenant/org/employees")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "一号员工",
                                "phone", "13911110001",
                                "jobTitle", "保洁员",
                                "hourlyRate", 45))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tenant/org/employees")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "超额员工",
                                "phone", "13911110002",
                                "jobTitle", "保洁员",
                                "hourlyRate", 45))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4033));

        // 5. Storage upload is HARD BLOCKED with 403 / code=4033 when storage ceiling is 0 MB
        MockMultipartFile testFile = new MockMultipartFile(
                "file", "proof.txt", MediaType.TEXT_PLAIN_VALUE, "cityclean-quota-test-content".getBytes());
        mockMvc.perform(multipart("/api/v1/tenant/files/upload")
                        .file(testFile)
                        .param("module", "quota_test")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4033));

        // 6. Tenant submits support ticket requesting quota expansion
        MvcResult tkRes = mockMvc.perform(post("/api/v1/tenant/support/tickets")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "QUOTA",
                                "subject", "申请增购员工席位与存储空间",
                                "content", "业务增长，请开通 +5 人席位并恢复 2GB 存储"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andReturn();
        long ticketId = objectMapper.readTree(tkRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 7. Platform Admin expands quota (+5 employees -> limit 6; restore 2048 MB storage) and resolves ticket
        mockMvc.perform(post("/api/v1/platform/tenants/" + tenantId + "/quota-addon")
                        .header("Authorization", "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "extraEmployees", -14,
                                "extraStorageMb", 0))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/platform/support/tickets/" + ticketId + "/reply")
                        .header("Authorization", "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED",
                                "reply", "已为您扩容至 6 人席位并恢复 2048 MB 存储，立即生效"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        // 8. Retrying employee creation & file upload now succeeds!
        mockMvc.perform(post("/api/v1/tenant/org/employees")
                        .header("Authorization", "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "扩容后二号员工",
                                "phone", "13911110002",
                                "jobTitle", "保洁员",
                                "hourlyRate", 45))))
                .andExpect(status().isOk());

        mockMvc.perform(multipart("/api/v1/tenant/files/upload")
                        .file(testFile)
                        .param("module", "quota_test")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isOk());

        // 9. Verify live tenant usage summary & platform monitoring snapshot
        mockMvc.perform(get("/api/v1/tenant/subscription/usage")
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeCount").value(2))
                .andExpect(jsonPath("$.data.employeeLimit").value(6));

        mockMvc.perform(get("/api/v1/platform/monitoring")
                        .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("HEALTHY"))
                .andExpect(jsonPath("$.data.services.mysql").value("UP"))
                .andExpect(jsonPath("$.data.services.redis").value("UP"))
                .andExpect(jsonPath("$.data.services.rabbitmq").value("UP"))
                .andExpect(jsonPath("$.data.metrics.employeeQuotaRejections").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.metrics.storageQuotaRejections").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    @Order(6)
    void verifyPhase4SmartDispatchAndAiBusinessAnalytics() throws Exception {
        String blueSkyToken = loginTenant("blue-sky", "admin", "Admin@123");
        String hongdaToken = loginTenant("hongda-clean", "admin", "Admin@123");

        // 1. SaaS Package Feature Gate: BASIC (blue-sky) must be blocked from AI Analytics with 403 / 4031
        mockMvc.perform(get("/api/v1/tenant/ai/analytics/overview")
                        .header("Authorization", "Bearer " + blueSkyToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(4031));

        // 2. Smart Dispatch Recommendation for Home Order & Unified Task
        JsonNode orders = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/home/orders")
                .header("Authorization", "Bearer " + hongdaToken)).andReturn().getResponse().getContentAsString()).path("data");
        long orderId = orders.get(0).path("id").asLong();

        mockMvc.perform(get("/api/v1/tenant/dispatch/recommend/home-order/" + orderId)
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidates.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.candidates[0].breakdown.skillScore").isNumber())
                .andExpect(jsonPath("$.data.candidates[0].breakdown.distanceScore").isNumber())
                .andExpect(jsonPath("$.data.candidates[0].breakdown.workloadScore").isNumber())
                .andExpect(jsonPath("$.data.candidates[0].breakdown.qualityScore").isNumber());

        // Find an assigned task to verify hard conflict exclusion in ad-hoc preview
        JsonNode tasks = objectMapper.readTree(mockMvc.perform(get("/api/v1/tenant/tasks")
                .header("Authorization", "Bearer " + hongdaToken)).andReturn().getResponse().getContentAsString()).path("data");
        JsonNode assignedTask = null;
        for (JsonNode t : tasks) {
            if (t.path("assignments").isArray() && t.path("assignments").size() > 0 && !t.path("scheduledDate").asText().isEmpty()) {
                assignedTask = t;
                break;
            }
        }
        assertThat(assignedTask).isNotNull();
        long busyEmpId = assignedTask.path("assignments").get(0).path("employeeId").asLong();

        mockMvc.perform(get("/api/v1/tenant/dispatch/recommend/task/" + assignedTask.path("id").asLong())
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recommendedTeam.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        MvcResult previewRes = mockMvc.perform(post("/api/v1/tenant/dispatch/recommend/preview")
                        .header("Authorization", "Bearer " + hongdaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "scheduledDate", assignedTask.path("scheduledDate").asText(),
                                "startTime", assignedTask.path("startTime").asText(),
                                "endTime", assignedTask.path("endTime").asText(),
                                "keywords", "深度保洁 擦玻璃",
                                "requiredStaff", 2))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode previewCandidates = objectMapper.readTree(previewRes.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .path("data").path("candidates");
        boolean foundBusyMarkedIneligible = false;
        for (JsonNode c : previewCandidates) {
            if (c.path("employeeId").asLong() == busyEmpId) {
                assertThat(c.path("eligible").asBoolean()).isFalse();
                assertThat(c.path("conflictReason").asText()).contains("时段冲突");
                foundBusyMarkedIneligible = true;
            }
        }
        assertThat(foundBusyMarkedIneligible).isTrue();

        // 3. AI Business Analytics Overview (ENTERPRISE: hongda-clean)
        mockMvc.perform(get("/api/v1/tenant/ai/analytics/overview")
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.healthScore").isNumber())
                .andExpect(jsonPath("$.data.healthDimensions.revenueHealth").isNumber())
                .andExpect(jsonPath("$.data.projectProfitability.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.employeeEfficiency.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.revenueForecast.next30dBaseline").isNumber())
                .andExpect(jsonPath("$.data.aiInsights.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // 4. Interactive AI Q&A
        MvcResult askRes = mockMvc.perform(post("/api/v1/tenant/ai/analytics/ask")
                        .header("Authorization", "Bearer " + hongdaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("question", "商业项目毛利率情况及优化建议？"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.highlights.length()").value(4))
                .andReturn();
        String askAnswer = objectMapper.readTree(askRes.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .path("data").path("answer").asText();
        assertThat(askAnswer).contains("毛利");

        // 5. Generate & Archive AI Diagnostic Report Snapshot
        mockMvc.perform(post("/api/v1/tenant/ai/analytics/reports/generate")
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.healthScore").isNumber());

        mockMvc.perform(get("/api/v1/tenant/ai/analytics/reports")
                        .header("Authorization", "Bearer " + hongdaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }
}
