package com.lab.equipment.common.result;

import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应封装
 * 前端 request.js 直接取 response.data，后端所有接口必须返回此结构
 */
@Data
public class Result<T> implements Serializable {

    private Integer code;
    private String message;
    private T data;

    public Result() {}

    public Result(Integer code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> Result<T> success() {
        return new Result<>(200, "操作成功", null);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(200, "操作成功", data);
    }

    public static <T> Result<T> success(String message, T data) {
        return new Result<>(200, message, data);
    }

    public static <T> Result<T> error(Integer code, String message) {
        return new Result<>(code, message, null);
    }

    public static <T> Result<T> error(String message) {
        return new Result<>(500, message, null);
    }

    // ========== 业务状态码快捷方法 ==========

    /** 4001 登录失败 */
    public static <T> Result<T> loginFail(String msg) {
        return new Result<>(4001, msg, null);
    }

    /** 4002 参数校验失败 */
    public static <T> Result<T> paramError(String msg) {
        return new Result<>(4002, msg, null);
    }

    /** 4003 业务冲突（如预约时间冲突） */
    public static <T> Result<T> conflict(String msg) {
        return new Result<>(4003, msg, null);
    }

    /** 4004 资源不存在 */
    public static <T> Result<T> notFound(String msg) {
        return new Result<>(4004, msg, null);
    }

    /** 4005 状态不允许 */
    public static <T> Result<T> badStatus(String msg) {
        return new Result<>(4005, msg, null);
    }

    /** 4006 AI 服务调用失败 */
    public static <T> Result<T> aiError(String msg) {
        return new Result<>(4006, msg, null);
    }
}
