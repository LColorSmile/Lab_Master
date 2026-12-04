package com.lab.equipment.service;

import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ReservationReminderService {
    private final JdbcTemplate db;
    private Long uid(){
        Long user=CurrentUserHolder.getCurrentUserId();
        if(user==null) throw new BusinessException("请先登录");
        return user;
    }
    private static final String WINDOW="r.user_id=? AND r.deleted=0 AND r.status='APPROVED' AND r.fulfill_status='NOT_STARTED' AND r.check_in_time IS NULL AND r.start_time>NOW() AND r.start_time<=DATE_ADD(NOW(),INTERVAL 15 MINUTE)";
    public Map<String,Object> upcoming(){
        List<Map<String,Object>> rows=db.queryForList("SELECT r.id,r.start_time,r.end_time,e.name AS equipment_name,e.location,n.acknowledged_at FROM reservation r LEFT JOIN equipment e ON e.id=r.equipment_id LEFT JOIN reservation_reminder n ON n.reservation_id=r.id AND n.start_time=r.start_time WHERE "+WINDOW+" ORDER BY r.start_time,r.id",uid());
        return Map.of("serverTime",LocalDateTime.now(),"items",rows,"advanceMinutes",15);
    }
    @Transactional
    public Map<String,Object> claim(long id){
        Long user=uid();
        // 锁住预约后重新校验；取消、签到、改签与认领串行。
        List<Map<String,Object>> rows=db.queryForList("SELECT r.start_time FROM reservation r WHERE r.id=? AND "+WINDOW+" FOR UPDATE",id,user);
        if(rows.isEmpty()) return Map.of("claimed",false);
        Object start=rows.get(0).get("start_time");
        db.update("INSERT IGNORE INTO reservation_reminder(reservation_id,start_time,user_id) VALUES(?,?,?)",id,start,user);
        String token=UUID.randomUUID().toString();
        int changed=db.update("UPDATE reservation_reminder SET claim_token=?,lease_until=DATE_ADD(NOW(),INTERVAL 30 SECOND) WHERE reservation_id=? AND start_time=? AND user_id=? AND acknowledged_at IS NULL AND (lease_until IS NULL OR lease_until<=NOW())",token,id,start,user);
        if(changed==0) return Map.of("claimed",false);
        // 返回锁定后重新读取的内容，避免列表获取后发生改签而展示旧时间。
        Map<String,Object> item=db.queryForMap("SELECT r.id,r.start_time,r.end_time,e.name AS equipment_name,e.location FROM reservation r LEFT JOIN equipment e ON e.id=r.equipment_id WHERE r.id=?",id);
        return Map.of("claimed",true,"token",token,"item",item);
    }
    public void acknowledge(long id,String token){
        if(token==null || token.length()>36) throw new BusinessException("无效提醒凭据");
        db.update("UPDATE reservation_reminder SET acknowledged_at=COALESCE(acknowledged_at,NOW()) WHERE reservation_id=? AND user_id=? AND claim_token=?",id,uid(),token);
    }
}
