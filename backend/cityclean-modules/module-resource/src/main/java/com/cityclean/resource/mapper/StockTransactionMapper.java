package com.cityclean.resource.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cityclean.resource.entity.StockTransaction;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface StockTransactionMapper extends BaseMapper<StockTransaction> {
}
