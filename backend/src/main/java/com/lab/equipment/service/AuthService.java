package com.lab.equipment.service;

import com.lab.equipment.dto.ForgotPasswordDTO;
import com.lab.equipment.dto.LoginDTO;
import com.lab.equipment.dto.RegisterDTO;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.vo.LoginVO;
import com.lab.equipment.vo.UserVO;

/**
 * 认证服务
 */
public interface AuthService {

    /** 用户登录 */
    LoginVO login(LoginDTO dto);

    /** 用户注册 */
    void register(RegisterDTO dto);

    /** 忘记密码：验证身份（username + phone 匹配） */
    void verifyIdentity(ForgotPasswordDTO dto);

    /** 重置密码（已验证身份后调用） */
    void resetPassword(ForgotPasswordDTO dto);

    /** 用户登出 */
    void logout();

    /** 获取当前用户信息 */
    UserVO getCurrentUser();

    /** 根据 ID 获取用户（内部使用） */
    SysUser getUserById(Long userId);
}
