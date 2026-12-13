package com.cityclean.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.commercial.entity.*;
import com.cityclean.commercial.service.CommercialService;
import com.cityclean.common.enums.UserType;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.entity.ServiceLocation;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.home.entity.CleaningService;
import com.cityclean.home.service.HomeOrderService;
import com.cityclean.org.entity.Department;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.entity.Team;
import com.cityclean.org.service.OrganizationService;
import com.cityclean.platform.entity.Tenant;
import com.cityclean.platform.service.PlatformTenantService;
import com.cityclean.system.entity.SysRole;
import com.cityclean.system.entity.SysUser;
import com.cityclean.system.mapper.SysRoleMapper;
import com.cityclean.system.mapper.SysUserMapper;
import com.cityclean.system.service.AuthService;
import com.cityclean.system.service.RbacService;
import com.cityclean.task.service.UnifiedTaskService;
import com.cityclean.tenant.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * Idempotent demo data seeder:
 * 1. SaaS Platform Admin (platform_admin / Admin@123)
 * 2. Tenant A: blue-sky (蓝天家政, BASIC package - Residential Cleaning only)
 * 3. Tenant B: hongda-clean (宏达物业保洁, ENTERPRISE package - Residential + Commercial dual business)
 */
@Slf4j
@Component
@org.springframework.core.annotation.Order(10)
@RequiredArgsConstructor
public class DemoDataSeeder implements CommandLineRunner {

    @Value("${cityclean.seed.enabled:true}")
    private boolean seedEnabled;

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final PlatformTenantService platformTenantService;
    private final AuthService authService;
    private final RbacService rbacService;
    private final OrganizationService orgService;
    private final CustomerService customerService;
    private final HomeOrderService homeOrderService;
    private final CommercialService commercialService;

    @Override
    public void run(String... args) {
        if (!seedEnabled) return;
        seedPlatformAdmin();
        seedBlueSkyTenant();
        seedHongdaTenant();
    }

    private void seedPlatformAdmin() {
        TenantContextHolder.callIgnoreTenant(() -> {
            SysUser existing = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getTenantId, 0L)
                    .eq(SysUser::getUsername, "platform_admin"));
            if (existing == null) {
                SysUser pa = new SysUser();
                pa.setTenantId(0L);
                pa.setUsername("platform_admin");
                pa.setPhone("13900000000");
                pa.setPasswordHash(passwordEncoder.encode("Admin@123"));
                pa.setRealName("平台超级管理员");
                pa.setUserType(UserType.PLATFORM_ADMIN.name());
                pa.setStatus("ACTIVE");
                userMapper.insert(pa);
                log.info("Seeded SaaS Platform Admin: platform_admin / Admin@123");
            }
            return null;
        });
    }

    private void seedBlueSkyTenant() {
        if (platformTenantService.findByCode("blue-sky") != null) return;
        log.info("Seeding Tenant A: blue-sky (蓝天家政 - 基础版家庭保洁)");

        authService.registerTenant(
                "blue-sky", "蓝天家庭保洁服务有限公司", "陈老板", "13700137000",
                "HOME", "BASIC", "admin", "Admin@123");
        Tenant tenant = platformTenantService.findByCode("blue-sky");

        TenantContextHolder.runWithTenant(tenant.getId(), () -> {
            Department dept = new Department();
            dept.setDeptCode("HOME-OPS");
            dept.setDeptName("家庭保洁运营部");
            orgService.createDepartment(dept);

            Team team = new Team();
            team.setTeamCode("BS-T1");
            team.setTeamName("浦西一班");
            team.setDeptId(dept.getId());
            team.setServiceArea("徐汇区/静安区");
            orgService.createTeam(team);

            Employee e1 = createEmp("BS001", "周阿姨", "13700137001", "高级保洁员", dept.getId(), team.getId(), "日常保洁,深度保洁", "48.00", "32.00");
            Employee e2 = createEmp("BS002", "吴阿姨", "13700137002", "家电清洗师", dept.getId(), team.getId(), "油烟机清洗,空调清洗", "55.00", "35.00");
            createEmp("BS003", "郑师傅（暂未开账号）", "13700137003", "开荒保洁员", dept.getId(), team.getId(), "开荒保洁,玻璃清洗", "50.00", "30.00");

            SysRole cleanerRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, "CLEANER"));
            rbacService.provisionAccountForEmployee(e1.getId(), "13700137001", "Admin@123", List.of(cleanerRole.getId()));
            rbacService.provisionAccountForEmployee(e2.getId(), "13700137002", "Admin@123", List.of(cleanerRole.getId()));

            CleaningService s1 = createHomeSvc("DAILY", "日常保洁（3小时）", "HOURLY", "60.00", "3.00", 1,
                    "[{\"areaName\":\"客厅\",\"itemTitle\":\"地面清扫与湿拖\"},{\"areaName\":\"厨房\",\"itemTitle\":\"台面与灶台表面擦拭\"},{\"areaName\":\"卫生间\",\"itemTitle\":\"台盆马桶清洁消毒\"}]");
            CleaningService s2 = createHomeSvc("DEEP", "全屋深度保洁", "PER_SQM", "6.50", "4.00", 2,
                    "[{\"areaName\":\"厨房\",\"itemTitle\":\"重油烟清理与橱柜擦拭\"},{\"areaName\":\"卫生间\",\"itemTitle\":\"玻璃水垢清除与地漏消毒\"},{\"areaName\":\"客厅卧室\",\"itemTitle\":\"全屋除尘与门窗框擦拭\"}]");

            Customer c1 = createCust("HOME", "林女士", "林女士", "13611112222", "VIP", "微信预约");
            ServiceLocation l1 = createLoc(c1.getId(), "徐汇翠湖天地", "上海市徐汇区淮海中路888弄3号1202", "徐汇区", "118", "31.216500", "121.456200");

            HomeOrderService.CreateOrderReq o1 = new HomeOrderService.CreateOrderReq();
            o1.setCustomerId(c1.getId());
            o1.setLocationId(l1.getId());
            o1.setServiceId(s1.getId());
            o1.setScheduledDate(LocalDate.now());
            o1.setStartTime(LocalTime.of(10, 0));
            o1.setEndTime(LocalTime.of(13, 0));
            o1.setSpecialRequirements("家有宠物猫，请使用宠物友好清洁剂");
            homeOrderService.createBooking(o1);

            HomeOrderService.CreateOrderReq o2 = new HomeOrderService.CreateOrderReq();
            o2.setCustomerId(c1.getId());
            o2.setLocationId(l1.getId());
            o2.setServiceId(s2.getId());
            o2.setScheduledDate(LocalDate.now().plusDays(1));
            o2.setStartTime(LocalTime.of(9, 0));
            o2.setEndTime(LocalTime.of(13, 0));
            Map<String, Object> created2 = homeOrderService.createBooking(o2);
            Long o2Id = (Long) created2.get("id");
            homeOrderService.confirmBooking(o2Id, "客服电话确认");
            homeOrderService.quoteOrder(o2Id, new BigDecimal("767.00"), new BigDecimal("67.00"), false, "VIP立减67元");
            homeOrderService.recordPayment(o2Id, new BigDecimal("700.00"), "WECHAT_TRANSFER", "WX20261212001", "微信全额付款");
        });
    }

    private void seedHongdaTenant() {
        if (platformTenantService.findByCode("hongda-clean") != null) return;
        log.info("Seeding Tenant B: hongda-clean (宏达物业保洁 - 企业版家庭+商业双业务)");

        authService.registerTenant(
                "hongda-clean", "宏达综合保洁与物业服务有限公司", "张总", "13800138000",
                "BOTH", "ENTERPRISE", "admin", "Admin@123");
        Tenant tenant = platformTenantService.findByCode("hongda-clean");

        TenantContextHolder.runWithTenant(tenant.getId(), () -> {
            Department homeDept = new Department();
            homeDept.setDeptCode("HD-HOME");
            homeDept.setDeptName("家庭保洁事业部");
            orgService.createDepartment(homeDept);

            Department commDept = new Department();
            commDept.setDeptCode("HD-COMM");
            commDept.setDeptName("商业保洁事业部");
            orgService.createDepartment(commDept);

            Team homeTeam = new Team();
            homeTeam.setTeamCode("HD-T1");
            homeTeam.setTeamName("浦东家庭精保班组");
            homeTeam.setDeptId(homeDept.getId());
            homeTeam.setServiceArea("浦东新区/世纪公园");
            orgService.createTeam(homeTeam);

            Team commTeam = new Team();
            commTeam.setTeamCode("HD-T2");
            commTeam.setTeamName("陆家嘴商保一班");
            commTeam.setDeptId(commDept.getId());
            commTeam.setServiceArea("陆家嘴金融城");
            orgService.createTeam(commTeam);

            Employee sup = createEmp("HD001", "刘主管", "13800138010", "保洁主管", commDept.getId(), commTeam.getId(), "质量巡检,班组调度", "65.00", "0.00");
            Employee li = createEmp("HD002", "李阿姨", "13800138001", "金牌保洁员", homeDept.getId(), homeTeam.getId(), "深度保洁,厨房除油,办公楼保洁", "50.00", "30.00");
            Employee wang = createEmp("HD003", "王师傅", "13800138002", "资深保洁员", commDept.getId(), commTeam.getId(), "开荒保洁,玻璃清洗,客厅精保", "52.00", "30.00");
            createEmp("HD004", "赵大姐", "13800138003", "驻场保洁员", commDept.getId(), commTeam.getId(), "大厅清洁,卫生间消杀", "42.00", "0.00");

            SysRole supRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, "SUPERVISOR"));
            SysRole cleanerRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, "CLEANER"));
            rbacService.provisionAccountForEmployee(sup.getId(), "supervisor1", "Admin@123", List.of(supRole.getId()));
            rbacService.provisionAccountForEmployee(li.getId(), "13800138001", "Admin@123", List.of(cleanerRole.getId()));
            rbacService.provisionAccountForEmployee(wang.getId(), "13800138002", "Admin@123", List.of(cleanerRole.getId()));

            // Residential services & multi-cleaner order
            CleaningService svcDeep = createHomeSvc("HD-DEEP", "家庭深度保洁（双人4小时）", "FIXED", "480.00", "4.00", 2,
                    "[{\"areaName\":\"厨房与卫生间\",\"itemTitle\":\"油烟机表面与灶台重油污清除\"},{\"areaName\":\"厨房与卫生间\",\"itemTitle\":\"卫生间玻璃水垢清除与全面消毒\"},{\"areaName\":\"客厅与卧室\",\"itemTitle\":\"全屋家具除尘与地板精拖\"},{\"areaName\":\"客厅与卧室\",\"itemTitle\":\"阳台窗轨清理与垃圾打包\"}]");
            CleaningService svcDaily = createHomeSvc("HD-DAILY", "家庭日常保洁", "HOURLY", "58.00", "3.00", 1,
                    "[{\"areaName\":\"全屋\",\"itemTitle\":\"吸尘拖地与台面整理\"},{\"areaName\":\"卫生间\",\"itemTitle\":\"马桶洗手盆消毒\"}]");

            Customer homeCust = createCust("HOME", "周先生", "周先生", "13912345678", "VIP", "老客转介绍");
            ServiceLocation homeLoc1 = createLoc(homeCust.getId(), "汤臣一品住宅", "上海市浦东新区花园石桥路28弄2号1501", "浦东新区", "160", "31.233500", "121.501200");
            createLoc(homeCust.getId(), "碧云别墅", "上海市浦东新区红枫路388弄12号", "浦东新区", "260", "31.242100", "121.589000");

            // Order 1: Dispatched to 2 cleaners with area division (Kitchen/Bath vs Living/Bedroom)
            HomeOrderService.CreateOrderReq orderReq = new HomeOrderService.CreateOrderReq();
            orderReq.setCustomerId(homeCust.getId());
            orderReq.setLocationId(homeLoc1.getId());
            orderReq.setServiceId(svcDeep.getId());
            orderReq.setScheduledDate(LocalDate.now());
            orderReq.setStartTime(LocalTime.of(9, 0));
            orderReq.setEndTime(LocalTime.of(12, 0));
            orderReq.setSpecialRequirements("大理石地面需用中性清洁剂，两位员工分工执行");
            Map<String, Object> order1 = homeOrderService.createBooking(orderReq);
            Long o1Id = (Long) order1.get("id");
            homeOrderService.confirmBooking(o1Id, "客服确认预约");
            homeOrderService.quoteOrder(o1Id, new BigDecimal("480.00"), new BigDecimal("30.00"), false, "VIP优惠30元");
            homeOrderService.recordPayment(o1Id, new BigDecimal("450.00"), "WECHAT_TRANSFER", "WX-HD-001", "微信扫码支付");

            UnifiedTaskService.AssignmentInput a1 = new UnifiedTaskService.AssignmentInput();
            a1.setEmployeeId(li.getId());
            a1.setAssignedArea("厨房与卫生间");
            a1.setIsLeader(true);
            UnifiedTaskService.AssignmentInput a2 = new UnifiedTaskService.AssignmentInput();
            a2.setEmployeeId(wang.getId());
            a2.setAssignedArea("客厅与卧室");
            a2.setIsLeader(false);
            homeOrderService.dispatchOrder(o1Id, List.of(a1, a2));

            // Order 2: Pending Dispatch (ready for live dispatch demo in Web Admin!)
            HomeOrderService.CreateOrderReq orderReq2 = new HomeOrderService.CreateOrderReq();
            orderReq2.setCustomerId(homeCust.getId());
            orderReq2.setLocationId(homeLoc1.getId());
            orderReq2.setServiceId(svcDaily.getId());
            orderReq2.setScheduledDate(LocalDate.now());
            orderReq2.setStartTime(LocalTime.of(17, 0));
            orderReq2.setEndTime(LocalTime.of(19, 0));
            Map<String, Object> order2 = homeOrderService.createBooking(orderReq2);
            Long o2Id = (Long) order2.get("id");
            homeOrderService.confirmBooking(o2Id, "确认需求");
            homeOrderService.quoteOrder(o2Id, new BigDecimal("174.00"), BigDecimal.ZERO, true, "老客户免预付直接待派单");

            // Commercial Cleaning: Enterprise customer -> Contract -> Project -> Sites -> Service Plans -> Auto tasks
            Customer entCust = createCust("ENTERPRISE", "星辰科技股份有限公司", "孙行政总监", "021-68889999", "KEY_ACCOUNT", "B端招投标");

            ServiceContract contract = new ServiceContract();
            contract.setContractNo("CT-2026-0001");
            contract.setCustomerId(entCust.getId());
            contract.setContractName("星辰科技上海总部年度驻场保洁合同");
            contract.setTotalAmount(new BigDecimal("600000.00"));
            contract.setMonthlyAmount(new BigDecimal("50000.00"));
            contract.setBillingCycle("MONTHLY");
            contract.setStartDate(LocalDate.now().minusMonths(1));
            contract.setEndDate(LocalDate.now().plusMonths(11));
            contract.setServiceStandard("A级写字楼保洁标准：大厅每日保洁，卫生间每日消杀，每月玻璃幕墙专项清洗");
            contract.setHeadcount(8);
            contract.setStatus("ACTIVE");
            commercialService.createContract(contract);

            CleaningProject proj = new CleaningProject();
            proj.setContractId(contract.getId());
            proj.setProjectCode("PRJ-XC-HQ");
            proj.setProjectName("星辰科技陆家嘴总部大楼保洁项目");
            proj.setDeptId(commDept.getId());
            proj.setTeamId(commTeam.getId());
            proj.setSupervisorEmployeeId(sup.getId());
            proj.setMonthlyBudget(new BigDecimal("50000.00"));
            proj.setHeadcount(6);
            commercialService.createProject(proj);

            ProjectSite site1 = new ProjectSite();
            site1.setProjectId(proj.getId());
            site1.setSiteName("A座 1F大厅与10-15F办公区");
            site1.setAddress("上海市浦东新区银城中路501号星辰大厦A座");
            site1.setLatitude(new BigDecimal("31.236100"));
            site1.setLongitude(new BigDecimal("121.505500"));
            site1.setGeofenceRadiusMeters(200);
            site1.setAreaSummary("8500㎡ 写字楼办公及公共区域");
            commercialService.createSite(site1);

            ServicePlan plan1 = new ServicePlan();
            plan1.setProjectId(proj.getId());
            plan1.setSiteId(site1.getId());
            plan1.setPlanName("办公楼日常保洁与卫生间消杀");
            plan1.setAreaName("大厅/办公区/卫生间");
            plan1.setServiceContent("1F大厅地面尘推、办公区垃圾清运、各楼层卫生间消毒补耗材");
            plan1.setFrequency("DAILY");
            plan1.setStartTime(LocalTime.of(13, 0));
            plan1.setEndTime(LocalTime.of(16, 0));
            plan1.setChecklistJson("[{\"areaName\":\"1F大厅\",\"itemTitle\":\"大理石地面尘推与玻璃门擦拭\"},{\"areaName\":\"办公区\",\"itemTitle\":\"工位垃圾桶清理与会议室桌面整理\"},{\"areaName\":\"卫生间\",\"itemTitle\":\"全面消杀、补充洗手液与擦手纸\"}]");
            plan1.setDefaultTeamId(commTeam.getId());
            plan1.setDefaultEmployeeIdsCsv(String.valueOf(li.getId()));
            plan1.setEnabled(1);
            commercialService.createPlan(plan1);

            // Auto-generate recurring commercial tasks for today + next 2 days
            commercialService.generateTasksForRange(plan1.getId(), LocalDate.now(), 3);
        });
    }

    private Employee createEmp(String no, String name, String phone, String title, Long deptId, Long teamId,
                               String skills, String hourly, String comm) {
        Employee e = new Employee();
        e.setEmpNo(no);
        e.setFullName(name);
        e.setPhone(phone);
        e.setJobTitle(title);
        e.setDeptId(deptId);
        e.setTeamId(teamId);
        e.setSkillsCsv(skills);
        e.setHourlyRate(new BigDecimal(hourly));
        e.setPieceCommissionRate(new BigDecimal(comm));
        return orgService.createEmployee(e);
    }

    private CleaningService createHomeSvc(String code, String name, String mode, String price, String hours, int staff, String checklist) {
        CleaningService s = new CleaningService();
        s.setServiceCode(code);
        s.setServiceName(name);
        s.setPricingMode(mode);
        s.setBasePrice(new BigDecimal(price));
        s.setEstimatedHours(new BigDecimal(hours));
        s.setRequiredStaff(staff);
        s.setDefaultChecklistJson(checklist);
        s.setBookable(1);
        return homeOrderService.createService(s);
    }

    private Customer createCust(String type, String name, String contact, String phone, String level, String source) {
        Customer c = new Customer();
        c.setCustomerType(type);
        c.setCustomerName(name);
        c.setContactName(contact);
        c.setPhone(phone);
        c.setLevelTag(level);
        c.setSourceChannel(source);
        return customerService.createCustomer(c);
    }

    private ServiceLocation createLoc(Long custId, String label, String addr, String district, String area, String lat, String lng) {
        ServiceLocation l = new ServiceLocation();
        l.setLabel(label);
        l.setAddress(addr);
        l.setDistrict(district);
        l.setAreaSqm(new BigDecimal(area));
        l.setLatitude(new BigDecimal(lat));
        l.setLongitude(new BigDecimal(lng));
        l.setIsDefault(1);
        return customerService.addLocation(custId, l);
    }
}
