package com.lab.equipment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 忘记密码 / 重置密码 DTO
 */
@Data
public class ForgotPasswordDTO {

    /** 账号：可以是用户名（注册时即手机号），也可以是昵称 */
    @NotBlank(message = "账号不能为空")
    private String username;

    /** 注册手机号 */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 新密码（可选；为空时仅做身份验证） */
    @Size(min = 8, max = 64, message = "密码长度至少 8 位")
    private String newPassword;
}
