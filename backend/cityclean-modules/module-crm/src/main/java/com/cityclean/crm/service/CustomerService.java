package com.cityclean.crm.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.entity.ServiceLocation;
import com.cityclean.crm.mapper.CustomerMapper;
import com.cityclean.crm.mapper.ServiceLocationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerMapper customerMapper;
    private final ServiceLocationMapper locationMapper;

    public List<Customer> listCustomers(String customerType, String keyword) {
        LambdaQueryWrapper<Customer> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(customerType)) {
            qw.eq(Customer::getCustomerType, customerType);
        }
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(Customer::getCustomerName, keyword)
                    .or().like(Customer::getPhone, keyword)
                    .or().like(Customer::getCustomerCode, keyword));
        }
        return customerMapper.selectList(qw.orderByDesc(Customer::getId));
    }

    public Customer getCustomer(Long id) {
        Customer c = customerMapper.selectById(id);
        if (c == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "客户不存在");
        }
        return c;
    }

    public Customer createCustomer(Customer req) {
        if (!StringUtils.hasText(req.getCustomerCode())) {
            String prefix = "ENTERPRISE".equals(req.getCustomerType()) ? "ENT" : "HOM";
            req.setCustomerCode(prefix + "-" + (System.currentTimeMillis() % 1000000));
        }
        if (!StringUtils.hasText(req.getCustomerType())) req.setCustomerType("HOME");
        if (!StringUtils.hasText(req.getLevelTag())) req.setLevelTag("NORMAL");
        if (!StringUtils.hasText(req.getStatus())) req.setStatus("ACTIVE");
        customerMapper.insert(req);
        return req;
    }

    public Customer updateCustomer(Long id, Customer req) {
        Customer existing = getCustomer(id);
        if (StringUtils.hasText(req.getCustomerName())) existing.setCustomerName(req.getCustomerName());
        if (req.getContactName() != null) existing.setContactName(req.getContactName());
        if (StringUtils.hasText(req.getPhone())) existing.setPhone(req.getPhone());
        if (StringUtils.hasText(req.getLevelTag())) existing.setLevelTag(req.getLevelTag());
        if (req.getSourceChannel() != null) existing.setSourceChannel(req.getSourceChannel());
        if (req.getNotes() != null) existing.setNotes(req.getNotes());
        customerMapper.updateById(existing);
        return existing;
    }

    public List<ServiceLocation> listLocations(Long customerId) {
        LambdaQueryWrapper<ServiceLocation> qw = new LambdaQueryWrapper<>();
        if (customerId != null) {
            qw.eq(ServiceLocation::getCustomerId, customerId);
        }
        return locationMapper.selectList(qw.orderByDesc(ServiceLocation::getIsDefault).orderByDesc(ServiceLocation::getId));
    }

    public ServiceLocation getLocation(Long locationId) {
        ServiceLocation loc = locationMapper.selectById(locationId);
        if (loc == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "服务地址不存在");
        }
        return loc;
    }

    public ServiceLocation addLocation(Long customerId, ServiceLocation loc) {
        getCustomer(customerId); // verifies tenant ownership
        loc.setCustomerId(customerId);
        if (loc.getIsDefault() == null) loc.setIsDefault(0);
        locationMapper.insert(loc);
        return loc;
    }
}
