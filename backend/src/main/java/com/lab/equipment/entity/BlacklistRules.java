package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 黑名单规则配置表（单例，固定 id=1）
 * <p>
 * v3.8：把「预约履约」的口径做成可配置项——签到窗口、签退窗口、违约阈值、
 * 自动拉黑开关与天数全部可改，避免把业务规则写死在代码里。
 * 结构与 reservation_rules 对齐，前端样式也仿照预约规则配置。
 */
@Data
@TableName("blacklist_rules")
public class BlacklistRules {

    @TableId
    private Integer id;

    /** 开始前多少分钟允许签到 */
    private Integer checkinBeforeMinutes;

    /** 开始后多少分钟内仍可签到，超过即判定「未签到」违约 */
    private Integer checkinLateMinutes;

    /** 结束后多少分钟内必须签退，超过即判定「未签退」违约 */
    private Integer checkoutWindowMinutes;

    /** 违约次数阈值：超过该值（即第 limit+1 次）才自动拉黑 */
    private Integer violationLimit;

    /** 违约统计周期（天）：0 表示不限制，统计全部历史 */
    private Integer violationWindowDays;

    /** 是否启用违约自动拉黑 */
    private Integer enableAutoBlacklist;

    /** 自动拉黑天数：0 表示永久拉黑，需管理员手动解除 */
    private Integer autoBlacklistDays;

    private LocalDateTime updateTime;

    /** 最后修改人 */
    private Long updateBy;
}
