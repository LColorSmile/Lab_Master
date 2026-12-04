package com.lab.equipment.vo;

import com.lab.equipment.entity.SysUser;
import lombok.Data;

/**
 * 登录响应 VO
 */
@Data
public class LoginVO {

    /** JWT Token */
    private String token;

    /** 当前用户基本信息 */
    private UserVO user;

    public static LoginVO of(String token, SysUser user) {
        LoginVO vo = new LoginVO();
        vo.token = token;
        vo.user = UserVO.from(user);
        return vo;
    }
}
