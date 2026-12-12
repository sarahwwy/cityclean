package com.cityclean.crm.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cityclean.crm.entity.Customer;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CustomerMapper extends BaseMapper<Customer> {
}
