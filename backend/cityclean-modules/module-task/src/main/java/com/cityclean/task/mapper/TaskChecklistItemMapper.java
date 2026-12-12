package com.cityclean.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cityclean.task.entity.TaskChecklistItem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TaskChecklistItemMapper extends BaseMapper<TaskChecklistItem> {
}
