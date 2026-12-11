package org.campusrepair.workorder.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.campusrepair.workorder.domain.WorkOrderEntity;

@Mapper
public interface WorkOrderMapper extends BaseMapper<WorkOrderEntity> {
}
