package com.atguigu.hllai.constants;

/**
 * 统一错误码枚举
 */
public enum ErrorCode {

    // ── 参数校验 1xxx ──
    INVALID_PARAM(1001, "请求参数不合法"),
    MISSING_PARAM(1002, "缺少必要参数"),

    // ── AI 服务 2xxx ──
    AI_SERVICE_ERROR(2001, "AI 服务暂时不可用，请稍后重试"),
    VECTOR_STORE_ERROR(2002, "向量存储服务异常，请稍后重试"),

    // ── 文件上传 3xxx ──
    FILE_UPLOAD_ERROR(3001, "文件上传失败"),
    FILE_NOT_FOUND(3002, "文件不存在"),
    FILE_UNSUPPORTED_TYPE(3003, "不支持的文件类型"),

    // ── 业务错误 4xxx ──
    COURSE_QUERY_ERROR(4001, "课程查询失败"),
    RESERVATION_ERROR(4002, "预约创建失败"),

    // ── 系统错误 5xxx ──
    INTERNAL_ERROR(5000, "系统内部错误"),
    DATABASE_ERROR(5001, "数据库异常");

    private final int code;
    private final String defaultMessage;

    ErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }

    public int getCode() {
        return code;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
