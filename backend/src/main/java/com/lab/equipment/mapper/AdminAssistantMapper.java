package com.lab.equipment.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import lombok.Data;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface AdminAssistantMapper {

    @Data
    class Candidate {
        private Long userId;
        private String username;
        private String nickname;
        private Long violationCount;
        private Long newViolationCount;
    }

    @Data
    class EquipmentUsage {
        private Long equipmentId;
        private String equipmentName;
        private Long completedCount;
        private BigDecimal actualHours;
        private Long approvedCount;
        private Long violatedCount;
    }

    @Select("""
            SELECT COUNT(DISTINCT user_id) FROM reservation
            WHERE deleted = 0 AND status = 'APPROVED' AND fulfill_status = 'VIOLATED'
              AND end_time >= #{since} AND end_time <= #{now}
            """)
    long countViolationUsers(@Param("since") LocalDateTime since,
                             @Param("now") LocalDateTime now);

    @Select("""
            SELECT COUNT(DISTINCT user_id) FROM blacklist
            WHERE type = 'USER' AND user_id IS NOT NULL
              AND (expire_time IS NULL OR expire_time > #{now})
            """)
    long countActiveBlacklistUsers(@Param("now") LocalDateTime now);

    @Select("""
            <script>
            SELECT e.id AS equipmentId, e.name AS equipmentName,
                   SUM(CASE WHEN r.fulfill_status = 'COMPLETED'
                                 AND r.check_in_time IS NOT NULL AND r.check_out_time IS NOT NULL
                                 AND r.check_out_time &gt; r.check_in_time THEN 1 ELSE 0 END) AS completedCount,
                   COALESCE(ROUND(SUM(CASE WHEN r.fulfill_status = 'COMPLETED'
                                 AND r.check_in_time IS NOT NULL AND r.check_out_time IS NOT NULL
                                 AND r.check_out_time &gt; r.check_in_time
                                 THEN TIMESTAMPDIFF(SECOND, r.check_in_time, r.check_out_time)
                                 ELSE 0 END) / 3600, 1), 0) AS actualHours,
                   COUNT(r.id) AS approvedCount,
                   SUM(CASE WHEN r.fulfill_status = 'VIOLATED' THEN 1 ELSE 0 END) AS violatedCount
            FROM reservation r JOIN equipment e ON e.id = r.equipment_id
            WHERE r.deleted = 0 AND e.deleted = 0 AND r.status = 'APPROVED'
              AND r.end_time &gt;= #{since} AND r.end_time &lt;= #{now}
            GROUP BY e.id, e.name
            <choose>
              <when test="bookingOnly">ORDER BY approvedCount DESC, e.id ASC</when>
              <otherwise>ORDER BY actualHours DESC, completedCount DESC, approvedCount DESC, e.id ASC</otherwise>
            </choose>
            LIMIT 5
            </script>
            """)
    List<EquipmentUsage> findEquipmentUsage(@Param("since") LocalDateTime since,
                                            @Param("now") LocalDateTime now,
                                            @Param("bookingOnly") boolean bookingOnly);

    @Select("""
            SELECT u.id AS userId, u.username, u.nickname,
                   COUNT(r.id) AS violationCount,
                   SUM(CASE WHEN r.violation_counted = 0 THEN 1 ELSE 0 END) AS newViolationCount
            FROM reservation r JOIN sys_user u ON u.id = r.user_id
            WHERE r.deleted = 0 AND r.status = 'APPROVED' AND r.fulfill_status = 'VIOLATED'
              AND r.end_time >= #{since} AND r.end_time <= #{now}
              AND u.deleted = 0 AND u.status = 'ACTIVE'
              AND u.role IN ('STUDENT', 'TEACHER')
              AND NOT EXISTS (
                  SELECT 1 FROM blacklist b WHERE b.type = 'USER' AND b.user_id = u.id
                    AND (b.expire_time IS NULL OR b.expire_time > #{now})
              )
            GROUP BY u.id, u.username, u.nickname
            HAVING COUNT(r.id) > #{threshold}
               AND SUM(CASE WHEN r.violation_counted = 0 THEN 1 ELSE 0 END) > 0
            ORDER BY violationCount DESC, u.id ASC
            LIMIT 101
            """)
    List<Candidate> findCandidates(@Param("since") LocalDateTime since,
                                   @Param("now") LocalDateTime now,
                                   @Param("threshold") int threshold);

}
