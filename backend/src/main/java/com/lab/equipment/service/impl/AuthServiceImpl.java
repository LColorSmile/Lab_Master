package com.lab.equipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.dto.ForgotPasswordDTO;
import com.lab.equipment.dto.LoginDTO;
import com.lab.equipment.dto.RegisterDTO;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.security.JwtUtil;
import com.lab.equipment.service.AuthService;
import com.lab.equipment.vo.LoginVO;
import com.lab.equipment.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 认证服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    /** 密码至少 8 位，包含数字、字母、符号三类 */
    private static final String PASSWORD_PATTERN = "^(?=.*\\d)(?=.*[a-zA-Z])(?=.*[^a-zA-Z0-9]).{8,}$";

    @Override
    public LoginVO login(LoginDTO dto) {
        // 1. 查询用户
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));

        if (user == null) {
            throw BusinessException.loginFail("用户名或密码错误");
        }

        // 2. 校验密码（BCrypt）
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            log.warn("用户 {} 密码错误", dto.getUsername());
            throw BusinessException.loginFail("用户名或密码错误");
        }

        // 3. 黑名单用户 允许登录（看设备、数据统计），但不能预约/报修
        // 预约和报修的禁止逻辑在 ReservationServiceImpl / RepairServiceImpl.create() 里

        // 4. 生成 JWT
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());
        log.info("用户 {} 登录成功, role={}", user.getUsername(), user.getRole());

        return LoginVO.of(token, user);
    }

    @Override
    public void register(RegisterDTO dto) {
        // 1. 密码强度校验
        if (!dto.getPassword().matches(PASSWORD_PATTERN)) {
            throw BusinessException.badRequest("密码至少 8 位，且必须包含数字、字母和符号三种");
        }

        // 2. 手机号（作为 username）不能重复
        Long count = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getPhone()));
        if (count != null && count > 0) {
            throw BusinessException.badRequest("该手机号已注册");
        }
        // 手机号也可能存在 phone 字段
        Long phoneCount = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getPhone, dto.getPhone()));
        if (phoneCount != null && phoneCount > 0) {
            throw BusinessException.badRequest("该手机号已注册");
        }

        // 3. 昵称必填校验（找回密码时要用昵称 + 手机号验证身份）
        String nickname = dto.getNickname() == null ? "" : dto.getNickname().trim();
        if (nickname.isEmpty()) {
            throw BusinessException.badRequest("昵称不能为空");
        }
        if (nickname.length() < 2 || nickname.length() > 20) {
            throw BusinessException.badRequest("昵称长度需在 2~20 个字符之间");
        }
        // 昵称不可重复：找回密码时靠 (昵称, 手机号) 唯一定位账号
        Long nicknameCount = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getNickname, nickname));
        if (nicknameCount != null && nicknameCount > 0) {
            throw BusinessException.badRequest("该昵称已被使用，请换一个");
        }

        // 4. 构建用户
        SysUser user = new SysUser();
        user.setUsername(dto.getPhone()); // 用手机号当登录账号
        user.setPhone(dto.getPhone());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(nickname);
        user.setRole("STUDENT");         // 自助注册一律学生
        user.setStatus("ACTIVE");
        user.setEmail(null);

        userMapper.insert(user);
        log.info("新用户注册成功: phone={}, nickname={}, id={}", dto.getPhone(), nickname, user.getId());
    }

    /**
     * 按「账号 + 手机号」双因子定位用户。
     * 账号可以是用户名，也可以是昵称：
     * 注册时 username 即手机号，若强制要求用户输入用户名，
     * 等于把同一个手机号填两遍，昵称也永远用不上。
     */
    private SysUser findUserByAccountAndPhone(String account, String phone) {
        return userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .and(w -> w.eq(SysUser::getUsername, account)
                        .or()
                        .eq(SysUser::getNickname, account))
                .eq(SysUser::getPhone, phone));
    }

    @Override
    public void verifyIdentity(ForgotPasswordDTO dto) {
        // 账号（用户名或昵称）和 phone 必须同时匹配同一个用户（双验证）
        SysUser user = findUserByAccountAndPhone(dto.getUsername(), dto.getPhone());
        if (user == null) {
            throw BusinessException.badRequest("账号与手机号不匹配，请核对后重试");
        }
        log.info("忘记密码身份验证通过: account={}, phone={}, userId={}",
                dto.getUsername(), dto.getPhone(), user.getId());
    }

    @Override
    public void resetPassword(ForgotPasswordDTO dto) {
        // 1. 密码强度校验
        if (!dto.getNewPassword().matches(PASSWORD_PATTERN)) {
            throw BusinessException.badRequest("密码至少 8 位，且必须包含数字、字母和符号三种");
        }
        // 2. 再做一次查询（防篡改）：账号（用户名或昵称）+ phone 双验证
        SysUser user = findUserByAccountAndPhone(dto.getUsername(), dto.getPhone());
        if (user == null) {
            throw BusinessException.badRequest("账号与手机号不匹配，请核对后重试");
        }
        // 3. 更新密码
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        userMapper.updateById(user);
        log.info("密码重置成功: username={}", dto.getUsername());
    }

    @Override
    public void logout() {
        // 无状态 JWT 无需服务端处理，前端自行清除 token
        log.info("用户登出");
    }

    @Override
    public UserVO getCurrentUser() {
        Long userId = CurrentUserHolder.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        SysUser user = getUserById(userId);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return UserVO.from(user);
    }

    @Override
    public SysUser getUserById(Long userId) {
        return userMapper.selectById(userId);
    }
}
