package com.cityclean.org.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cityclean.org.entity.Employee;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EmployeeMapper extends BaseMapper<Employee> {
}
