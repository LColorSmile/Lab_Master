package com.lab.equipment.controller;

import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.dto.ForgotPasswordDTO;
import com.lab.equipment.dto.LoginDTO;
import com.lab.equipment.dto.RegisterDTO;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.service.AuthService;
import com.lab.equipment.vo.LoginVO;
import com.lab.equipment.vo.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * 认证控制器
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final SysUserMapper userMapper;

    /**
     * 用户登录
     * POST /api/auth/login
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        LoginVO result = authService.login(dto);
        return Result.success("登录成功", result);
    }

    /**
     * 用户注册
     * POST /api/auth/register
     */
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterDTO dto) {
        authService.register(dto);
        return Result.success("注册成功，请登录", null);
    }

    /**
     * 忘记密码：验证身份 + 重置密码（一个接口两种模式）
     * POST /api/auth/forgot-password
     * - newPassword 为空：仅验证账号+手机号是否匹配
     * - newPassword 有值：验证通过后重置密码
     */
    @PostMapping("/forgot-password")
    public Result<Void> forgotPassword(@Valid @RequestBody ForgotPasswordDTO dto) {
        if (dto.getNewPassword() == null || dto.getNewPassword().isBlank()) {
            authService.verifyIdentity(dto);
            return Result.success("身份验证通过，请设置新密码", null);
        } else {
            authService.resetPassword(dto);
            return Result.success("密码重置成功", null);
        }
    }

    /**
     * 用户登出
     * POST /api/auth/logout
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.success("登出成功", null);
    }

    /**
     * 获取当前用户信息
     * GET /api/auth/profile
     */
    @GetMapping("/profile")
    public Result<UserVO> profile() {
        UserVO user = authService.getCurrentUser();
        return Result.success(user);
    }

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    /**
     * 更新当前用户资料（昵称、邮箱）
     * PUT /api/auth/profile
     */
    @PutMapping("/profile")
    public Result<UserVO> updateProfile(@RequestBody Map<String, String> body) {//接收 修改内容
        Long uid = CurrentUserHolder.getCurrentUserId();//确认修改谁
        if (uid == null) throw BusinessException.forbidden("未登录");

        SysUser user = userMapper.selectById(uid);
        if (user == null) throw BusinessException.notFound("用户不存在");

        // 昵称：最长 30 字符，允许为空（清除）
        if (body.containsKey("nickname")) {
            String nickname = body.get("nickname");
            if (nickname != null && nickname.length() > 30) {
                throw new BusinessException("昵称不能超过 30 个字符");
            }
            user.setNickname(nickname);//执行修改名称
        }

        // 邮箱：格式校验，允许为空（清除）
        if (body.containsKey("email")) {
            String email = body.get("email");
            if (email != null && !email.isBlank() && !EMAIL_PATTERN.matcher(email).matches()) {
                throw new BusinessException("邮箱格式不正确");
            }
            user.setEmail(email == null || email.isBlank() ? null : email.trim());//执行修改邮箱
        }

        userMapper.updateById(user);//保存更新后的数据
        return Result.success("资料更新成功", UserVO.from(userMapper.selectById(uid)));
    }
}
