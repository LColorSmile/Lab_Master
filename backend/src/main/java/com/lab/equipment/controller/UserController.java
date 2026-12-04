package com.lab.equipment.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.common.result.Result;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.SysUserMapper;
import com.lab.equipment.security.CurrentUserHolder;
import com.lab.equipment.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

/**
 * 用户管理控制器
 * <p>
 * 权限分层（v3.3 职能重划）：
 * <ul>
 *   <li>列表查询 {@code GET /api/users}：SYS_ADMIN + ADMIN，ADMIN 只读。
 *       实验室管理员审批预约时需要确认申请人身份，因此放行只读；
 *       返回体为 {@link UserVO}，本身不含密码。</li>
 *   <li>写操作（建号 / 改资料 / 改角色 / 重置密码 / 启停 / 删除）：仅 SYS_ADMIN。
 *       这些动作改变的是他人的权利边界，属配置主权，不下放给运营角色。</li>
 * </ul>
 * 另加两项自我保护：不能改自己的角色与状态、不能删自己、系统必须保留至少一名 SYS_ADMIN。
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SYS_ADMIN', 'ADMIN')")
public class UserController {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    /** 分页查询用户（SYS_ADMIN 与 ADMIN 均可） */
    @GetMapping
    public Result<Page<UserVO>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String role) {

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();//查询条件构造器
        if (username != null && !username.isBlank()) wrapper.like(SysUser::getUsername, username);
        if (role != null && !role.isBlank()) wrapper.eq(SysUser::getRole, role);
        wrapper.orderByDesc(SysUser::getCreateTime);//按创建时间倒序排序

        Page<SysUser> userPage = userMapper.selectPage(new Page<>(page, size), wrapper);
        Page<UserVO> voPage = new Page<>(userPage.getCurrent(), userPage.getSize(), userPage.getTotal());
        voPage.setRecords(userPage.getRecords().stream().map(UserVO::from).toList());
        return Result.success(voPage);
    }

    /** 新增用户 */
    @PostMapping
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<UserVO> create(@RequestBody SysUser user) {
        // 检查用户名重复
        Long count = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, user.getUsername()));
        if (count > 0) {
            throw BusinessException.conflict("用户名已存在");
        }
        // 密码 BCrypt 加密
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getStatus() == null) user.setStatus("ACTIVE");
        userMapper.insert(user);
        return Result.success("新增成功", UserVO.from(user));
    }

    /** 更新用户信息 */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<UserVO> update(@PathVariable Long id, @RequestBody SysUser user) {
        SysUser exist = userMapper.selectById(id);
        if (exist == null) throw BusinessException.notFound("用户不存在");
        assertNotSelfPrivilegeEscalation(id, exist, user);
        assertLastSysAdminSafe(id, user.getRole());
        user.setId(id);
        user.setPassword(null); // 不通过此接口改密码
        userMapper.updateById(user);
        return Result.success(UserVO.from(userMapper.selectById(id)));
    }

    /** 重置密码 */
    @PutMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> resetPassword(@PathVariable Long id, @RequestBody java.util.Map<String, String> body) {
        SysUser exist = userMapper.selectById(id);
        if (exist == null) throw BusinessException.notFound("用户不存在");
        String newPassword = body.getOrDefault("newPassword", "123456");
        exist.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(exist);
        return Result.success("密码已重置", null);
    }

    /** 启用/禁用账号 */
    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody java.util.Map<String, String> body) {
        SysUser exist = userMapper.selectById(id);
        if (exist == null) throw BusinessException.notFound("用户不存在");
        if (isSelf(id)) throw BusinessException.forbidden("不能修改自己的账号状态");
        exist.setStatus(body.get("status"));
        userMapper.updateById(exist);
        return Result.success("状态已更新", null);
    }

    /** 删除用户 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        if (isSelf(id)) throw BusinessException.forbidden("不能删除当前登录账号");
        assertLastSysAdminSafe(id, "DELETED");
        userMapper.deleteById(id);
        return Result.success("删除成功", null);
    }

    // ========== 自我保护 ==========

    private boolean isSelf(Long targetId) {
        Long currentId = CurrentUserHolder.getCurrentUserId();
        return currentId != null && currentId.equals(targetId);
    }

    /**
     * 不允许修改自己的角色或状态。
     * 否则系统管理员可把自己降级成学生导致系统无人可管，或误禁用自己。
     */
    private void assertNotSelfPrivilegeEscalation(Long id, SysUser exist, SysUser incoming) {
        if (!isSelf(id)) return;
        if (incoming.getRole() != null && !incoming.getRole().equals(exist.getRole())) {
            throw BusinessException.forbidden("不能修改自己的角色，请由其他系统管理员操作");
        }
        if (incoming.getStatus() != null && !incoming.getStatus().equals(exist.getStatus())) {
            throw BusinessException.forbidden("不能修改自己的账号状态");
        }
    }

    /**
     * 删除或降级系统管理员前，保证系统至少还剩一名 SYS_ADMIN。
     *
     * @param newRole 变更后的角色；删除场景传任意非 SYS_ADMIN 值
     */
    private void assertLastSysAdminSafe(Long id, String newRole) {
        SysUser exist = userMapper.selectById(id);
        if (exist == null || !"SYS_ADMIN".equals(exist.getRole())) return;
        if (newRole != null && "SYS_ADMIN".equals(newRole)) return;
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getRole, "SYS_ADMIN"));
        if (count != null && count <= 1) {
            throw BusinessException.forbidden("系统必须保留至少一名系统管理员");
        }
    }
}
