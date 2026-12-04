package com.lab.equipment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lab.equipment.entity.Reservation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import lombok.Data;
import java.util.Collection;
import java.util.List;

@Mapper
public interface ReservationMapper extends BaseMapper<Reservation> {
    /** 按整次预约分页，避免同批设备被拆到不同页。状态筛选匹配批次中的任一设备。 */
    @Select("""
            SELECT r.* FROM reservation r JOIN (
              SELECT MIN(id) AS id FROM reservation
              WHERE deleted=0 AND user_id=#{userId}
              GROUP BY CASE WHEN batch_group_id IS NULL OR batch_group_id=''
                THEN CONCAT('single:',id) ELSE CONCAT('batch:',batch_group_id) END
              HAVING SUM(CASE WHEN #{status} IS NULL OR #{status}='' OR status=#{status} THEN 1 ELSE 0 END)>0
            ) g ON r.id=g.id ORDER BY r.create_time DESC,r.id DESC
            """)
    com.baomidou.mybatisplus.extension.plugins.pagination.Page<Reservation> selectMyGroupHeads(
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<Reservation> page,
            @Param("userId") Long userId, @Param("status") String status);

    @Select("SELECT * FROM reservation WHERE id=#{id} AND deleted=0 FOR UPDATE")
    Reservation lockReservation(@Param("id") Long id);

    @Data
    class EquipmentUsage {
        private Long equipmentId;
        private Integer reservationCount;
        private Double totalHours;
    }

    /** 已批准预约数，以及已完成履约的实际使用时长；列表、详情和快照共用。 */
    @Select("""
            <script>
            SELECT equipment_id AS equipmentId, COUNT(*) AS reservationCount,
                   ROUND(SUM(CASE WHEN fulfill_status = 'COMPLETED'
                         AND check_in_time IS NOT NULL AND check_out_time &gt; check_in_time
                         THEN TIMESTAMPDIFF(SECOND, check_in_time, check_out_time)
                         ELSE 0 END) / 3600, 1) AS totalHours
            FROM reservation
            WHERE deleted = 0 AND status = 'APPROVED' AND equipment_id IN
              <foreach collection="equipmentIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY equipment_id
            </script>
            """)
    List<EquipmentUsage> summarizeEquipmentUsage(@Param("equipmentIds") Collection<Long> equipmentIds);
}
