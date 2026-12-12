package com.cityclean.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cityclean.task.entity.TaskEventLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TaskEventLogMapper extends BaseMapper<TaskEventLog> {
}
