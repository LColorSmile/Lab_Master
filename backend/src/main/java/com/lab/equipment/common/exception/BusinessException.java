package com.lab.equipment.common.exception;

import lombok.Getter;

/**
 * 自定义业务异常
 */
@Getter
public class BusinessException extends RuntimeException {

    private final Integer code;

    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(String message) {
        super(message);
        this.code = 4002;
    }

    // ========== 业务码快捷构造 ==========

    public static BusinessException loginFail(String msg) {
        return new BusinessException(4001, msg);
    }

    public static BusinessException paramError(String msg) {
        return new BusinessException(4002, msg);
    }

    public static BusinessException conflict(String msg) {
        return new BusinessException(4003, msg);
    }

    public static BusinessException notFound(String msg) {
        return new BusinessException(4004, msg);
    }

    public static BusinessException badStatus(String msg) {
        return new BusinessException(4005, msg);
    }

    public static BusinessException aiError(String msg) {
        return new BusinessException(4006, msg);
    }

    public static BusinessException forbidden(String msg) {
        return new BusinessException(403, msg);
    }

    public static BusinessException badRequest(String msg) {
        return new BusinessException(400, msg);
    }
}
