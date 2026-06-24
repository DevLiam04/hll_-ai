package com.atguigu.hllai.VO;

import java.time.Instant;

/**
 * 统一错误响应体
 */
public class ErrorResponse {

    private final int code;
    private final String message;
    private final long timestamp;
    private final String path;

    public ErrorResponse(int code, String message, String path) {
        this.code = code;
        this.message = message;
        this.timestamp = Instant.now().toEpochMilli();
        this.path = path;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getPath() {
        return path;
    }
}
