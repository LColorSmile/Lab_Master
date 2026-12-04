package com.lab.equipment.service;

import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.security.CurrentUserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.*;

/** 学习会话使用用户行锁串行化；客户端不提供用户 ID 或已读时长。 */
@Service
@RequiredArgsConstructor
public class LearningService {
    private final JdbcTemplate db;
    public record CourseItem(Long knowledgeId, int requiredSeconds) {}
    public record Reading(String token, String action) {}
    private Long uid() {
        Long id = CurrentUserHolder.getCurrentUserId();
        if (id == null) throw new BusinessException("请先登录");
        return id;
    }
    private void lockUser(Long id) {
        if (db.queryForList("SELECT id FROM sys_user WHERE id=? AND deleted=0 FOR UPDATE", id).isEmpty())
            throw new BusinessException("用户不存在");
    }
    public List<Map<String,Object>> course() {
        return db.queryForList("SELECT c.knowledge_id,c.required_seconds,k.title,k.enabled FROM learning_course c JOIN ai_knowledge k ON k.id=c.knowledge_id WHERE k.deleted=0 ORDER BY c.position_no");
    }
    @Transactional
    public void configure(List<CourseItem> items) {
        if (items == null || items.isEmpty() || items.size()>10) throw new BusinessException("请选择 1 至 10 篇学习文章");
        Set<Long> ids = new HashSet<>();
        for (CourseItem item:items) {
            if (item == null || item.knowledgeId()==null || !ids.add(item.knowledgeId()) || item.requiredSeconds()<60 || item.requiredSeconds()>1800)
                throw new BusinessException("文章不能重复，阅读时长须为 60 至 1800 秒");
            if (db.queryForObject("SELECT COUNT(*) FROM ai_knowledge WHERE id=? AND enabled=1 AND deleted=0", Integer.class,item.knowledgeId())!=1)
                throw new BusinessException("只能选择已启用的知识文章");
        }
        // 固定配置行锁也保护任务创建时的课程快照。
        db.queryForList("SELECT id FROM blacklist_rules WHERE id=1 FOR UPDATE");
        db.update("DELETE FROM learning_course");
        for(int i=0;i<items.size();i++) db.update("INSERT INTO learning_course VALUES(?,?,?)",items.get(i).knowledgeId(),items.get(i).requiredSeconds(),i);
    }
    public List<Map<String,Object>> mine() {
        return db.queryForList("SELECT b.id,b.reason,b.expire_time,t.id AS task_id,t.released_at FROM blacklist b LEFT JOIN blacklist_learning t ON t.blacklist_id=b.id WHERE b.type='USER' AND b.user_id=? AND (b.expire_time IS NULL OR b.expire_time>NOW()) ORDER BY b.id DESC",uid());
    }
    public List<Map<String,Object>> history() {
        return db.queryForList("SELECT id,blacklist_id,user_id,original_reason,original_expire_time,created_at,released_at FROM blacklist_learning ORDER BY id DESC LIMIT 200");
    }
    private Map<String,Object> validBan(long id,Long user) {
        List<Map<String,Object>> rows=db.queryForList("SELECT * FROM blacklist WHERE id=? AND user_id=? AND type='USER' FOR UPDATE",id,user);
        if(rows.isEmpty()) throw new BusinessException("该限制不存在或不属于您");
        Object expiry=rows.get(0).get("expire_time");
        if(expiry==null) throw new BusinessException("永久黑名单不能通过学习解除，请联系管理员");
        if(!dateTime(expiry).isAfter(LocalDateTime.now())) throw new BusinessException("该限制已经失效，请刷新页面");
        return rows.get(0);
    }
    @Transactional
    public Map<String,Object> start(long blacklistId) {
        Long user=uid(); lockUser(user);
        Map<String,Object> ban=validBan(blacklistId,user);
        List<Map<String,Object>> tasks=db.queryForList("SELECT id FROM blacklist_learning WHERE blacklist_id=? AND user_id=?",blacklistId,user);
        if(!tasks.isEmpty()) return detail(((Number)tasks.get(0).get("id")).longValue());
        db.queryForList("SELECT id FROM blacklist_rules WHERE id=1 FOR UPDATE");
        List<Map<String,Object>> articles=db.queryForList("SELECT c.*,k.title,k.content FROM learning_course c JOIN ai_knowledge k ON k.id=c.knowledge_id WHERE k.enabled=1 AND k.deleted=0 ORDER BY c.position_no");
        if(articles.isEmpty() || articles.size()!=db.queryForObject("SELECT COUNT(*) FROM learning_course",Integer.class))
            throw new BusinessException("学习内容尚未配置或已停用，请联系系统管理员");
        db.update("INSERT INTO blacklist_learning(blacklist_id,user_id,original_expire_time,original_reason,created_at) VALUES(?,?,?,?,NOW())",blacklistId,user,ban.get("expire_time"),ban.get("reason"));
        long task=db.queryForObject("SELECT id FROM blacklist_learning WHERE blacklist_id=?",Long.class,blacklistId);
        for(Map<String,Object> a:articles) db.update("INSERT INTO blacklist_learning_article(task_id,knowledge_id,title,content,required_seconds) VALUES(?,?,?,?,?)",task,a.get("knowledge_id"),a.get("title"),a.get("content"),a.get("required_seconds"));
        return detail(task);
    }
    public Map<String,Object> detail(long id) {
        List<Map<String,Object>> rows=db.queryForList("SELECT id,blacklist_id,original_expire_time,released_at FROM blacklist_learning WHERE id=? AND user_id=?",id,uid());
        if(rows.isEmpty()) throw new BusinessException("学习任务不存在");
        Map<String,Object> result=new HashMap<>(rows.get(0));
        result.put("articles",db.queryForList("SELECT knowledge_id,title,content,required_seconds,read_seconds,confirmed_at FROM blacklist_learning_article WHERE task_id=? ORDER BY knowledge_id",id));
        return result;
    }
    /** 超过 20 秒的心跳空档不计入，避免刷新、离线和后台等待累计时长。 */
    public static int credit(LocalDateTime previous,LocalDateTime now) {
        if(previous==null) return 0;
        long seconds=Duration.between(previous,now).getSeconds();
        return seconds>=0 && seconds<=20 ? (int)Math.min(seconds,15) : 0;
    }
    private static LocalDateTime dateTime(Object value) {
        // MySQL Connector/J 对 DATETIME 返回 LocalDateTime，部分驱动返回 Timestamp。
        return value instanceof LocalDateTime local ? local : ((Timestamp)value).toLocalDateTime();
    }
    @Transactional
    public Map<String,Object> read(long taskId,long articleId,Reading request) {
        if(request==null || request.action()==null) throw new BusinessException("请选择阅读操作");
        Long user=uid(); lockUser(user);
        Map<String,Object> task=ownedTask(taskId,user);
        validBan(((Number)task.get("blacklist_id")).longValue(),user);
        if(db.queryForObject("SELECT COUNT(*) FROM blacklist_learning_article WHERE task_id=? AND knowledge_id=?",Integer.class,taskId,articleId)!=1)
            throw new BusinessException("文章不属于该学习任务");
        LocalDateTime now=LocalDateTime.now();
        String token=request.token();
        if("open".equals(request.action())) {
            token=UUID.randomUUID().toString();
            db.update("UPDATE blacklist_learning SET active_article_id=?,session_token=?,heartbeat_at=? WHERE id=?",articleId,token,now,taskId);
        } else {
            if(token==null || !token.equals(task.get("session_token")) || !Objects.equals(articleId, task.get("active_article_id")==null?null:((Number)task.get("active_article_id")).longValue()))
                throw new BusinessException("阅读会话已更新，请重新打开文章");
            if(!Set.of("heartbeat","pause","confirm").contains(request.action())) throw new BusinessException("无效阅读操作");
            Object last=task.get("heartbeat_at");
            int seconds=credit(last==null?null:dateTime(last),now);
            db.update("UPDATE blacklist_learning_article SET read_seconds=LEAST(required_seconds,read_seconds+?) WHERE task_id=? AND knowledge_id=?",seconds,taskId,articleId);
            db.update("UPDATE blacklist_learning SET heartbeat_at=? WHERE id=?","pause".equals(request.action())?null:now,taskId);
            if("confirm".equals(request.action())) {
                int done=db.update("UPDATE blacklist_learning_article SET confirmed_at=COALESCE(confirmed_at,NOW()) WHERE task_id=? AND knowledge_id=? AND read_seconds>=required_seconds",taskId,articleId);
                if(done==0) throw new BusinessException("阅读时间尚未达到要求");
            }
        }
        Map<String,Object> result=detail(taskId); result.put("token",token); return result;
    }
    private Map<String,Object> ownedTask(long task,Long user) {
        List<Map<String,Object>> rows=db.queryForList("SELECT * FROM blacklist_learning WHERE id=? AND user_id=? FOR UPDATE",task,user);
        if(rows.isEmpty()) throw new BusinessException("学习任务不存在");
        return rows.get(0);
    }
    @Transactional
    public Map<String,Object> release(long taskId) {
        Long user=uid(); lockUser(user);
        Map<String,Object> task=ownedTask(taskId,user);
        if(task.get("released_at")!=null) return detail(taskId);
        long banId=((Number)task.get("blacklist_id")).longValue();
        validBan(banId,user);
        int total=db.queryForObject("SELECT COUNT(*) FROM blacklist_learning_article WHERE task_id=?",Integer.class,taskId);
        int unfinished=db.queryForObject("SELECT COUNT(*) FROM blacklist_learning_article WHERE task_id=? AND (confirmed_at IS NULL OR read_seconds<required_seconds)",Integer.class,taskId);
        if(total==0 || unfinished>0) throw new BusinessException("请先完成全部文章的阅读确认");
        // 保留处罚及原期限；现有预约校验按 expire_time 判断，自然恢复预约资格。
        db.update("UPDATE blacklist SET expire_time=NOW() WHERE id=? AND user_id=? AND expire_time IS NOT NULL",banId,user);
        db.update("UPDATE blacklist_learning SET released_at=NOW(),heartbeat_at=NULL,session_token=NULL WHERE id=?",taskId);
        // 不清空违约历史，仅将解除前已有违约标记为已处理。新的违约仍参与累计判定。
        db.update("UPDATE reservation SET violation_counted=1 WHERE user_id=? AND fulfill_status='VIOLATED' AND deleted=0",user);
        return detail(taskId);
    }
}
