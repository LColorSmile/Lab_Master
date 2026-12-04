package com.lab.equipment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lab.equipment.entity.Equipment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface EquipmentMapper extends BaseMapper<Equipment> {
    @Select("SELECT id FROM equipment WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Long lockEquipment(@Param("id") Long id);
}
