package com.lab.equipment.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.lab.equipment.entity.SysUser;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户信息 VO（返回给前端，不含密码）
 */
@Data
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private String role;
    private String avatar;
    private String email;
    private String phone;
    private String status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public static UserVO from(SysUser user) {
        if (user == null) return null;
        UserVO vo = new UserVO();
        vo.id = user.getId();
        vo.username = user.getUsername();
        vo.nickname = user.getNickname();
        vo.role = user.getRole();
        vo.avatar = user.getAvatar();
        vo.email = user.getEmail();
        vo.phone = user.getPhone();
        vo.status = user.getStatus();
        vo.createTime = user.getCreateTime();
        return vo;
    }
}
