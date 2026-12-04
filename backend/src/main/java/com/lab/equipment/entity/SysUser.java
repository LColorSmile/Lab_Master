package com.lab.equipment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;//用lombok生成SysUser属性的getter、setter方法
import lombok.EqualsAndHashCode;

/**
 * 用户表
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")//指定用户表
public class SysUser extends BaseEntity {

    /** 登录账号（唯一） */
    private String username;

    /** BCrypt 加密密码 */
    private String password;

    /** 显示昵称 */
    private String nickname;

    /** 角色：SYS_ADMIN / ADMIN / TEACHER / STUDENT */
    private String role;

    /** 邮箱 */
    private String email;

    /** 手机号 */
    private String phone;

    /** 头像 URL */
    private String avatar;

    /** 状态：ACTIVE / DISABLED */
    private String status;
}
