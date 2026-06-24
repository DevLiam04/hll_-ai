package com.atguigu.hllai.exception;

import com.atguigu.hllai.VO.ErrorResponse;
import com.atguigu.hllai.constants.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器，统一拦截 Controller 层抛出的异常并返回规范的 ErrorResponse
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ── 业务 & 参数异常 400 ──

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        log.warn("业务异常 [{}] {} — path={}", ex.getErrorCode().getCode(), ex.getMessage(), request.getRequestURI());
        ErrorResponse body = new ErrorResponse(ex.getErrorCode().getCode(), ex.getMessage(), request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("参数校验失败 — path={}, detail={}", request.getRequestURI(), ex.getMessage());
        ErrorResponse body = new ErrorResponse(
                ErrorCode.INVALID_PARAM.getCode(), ex.getMessage(), request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException ex,
                                                             HttpServletRequest request) {
        log.warn("缺少必要参数 {} — path={}", ex.getParameterName(), request.getRequestURI());
        ErrorResponse body = new ErrorResponse(
                ErrorCode.MISSING_PARAM.getCode(),
                "缺少必要参数: " + ex.getParameterName(),
                request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                             HttpServletRequest request) {
        log.warn("参数类型不匹配 {} — path={}", ex.getName(), request.getRequestURI());
        ErrorResponse body = new ErrorResponse(
                ErrorCode.INVALID_PARAM.getCode(),
                "参数类型不合法: " + ex.getName(),
                request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMessageNotReadable(HttpMessageNotReadableException ex,
                                                                   HttpServletRequest request) {
        log.warn("请求体解析失败 — path={}", request.getRequestURI());
        ErrorResponse body = new ErrorResponse(
                ErrorCode.INVALID_PARAM.getCode(), "请求体格式不正确", request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    // ── 文件上传异常 ──

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex,
                                                              HttpServletRequest request) {
        log.warn("文件上传过大 — path={}, maxSize={}", request.getRequestURI(),
                ex.getMaxUploadSize());
        ErrorResponse body = new ErrorResponse(
                ErrorCode.FILE_UPLOAD_ERROR.getCode(),
                "上传文件大小超过限制 (" + ex.getMaxUploadSize() / 1024 / 1024 + "MB)",
                request.getRequestURI());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipartException(MultipartException ex,
                                                                   HttpServletRequest request) {
        log.warn("文件上传请求异常 — path={}", request.getRequestURI(), ex);
        ErrorResponse body = new ErrorResponse(
                ErrorCode.FILE_UPLOAD_ERROR.getCode(), "文件上传请求格式不正确", request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex,
                                                            HttpServletRequest request) {
        log.warn("缺少文件参数 {} — path={}", ex.getRequestPartName(), request.getRequestURI());
        ErrorResponse body = new ErrorResponse(
                ErrorCode.MISSING_PARAM.getCode(),
                "缺少必要文件参数: " + ex.getRequestPartName(),
                request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    // ── 404 ──

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoHandlerFound(NoHandlerFoundException ex,
                                                               HttpServletRequest request) {
        log.warn("请求路径不存在 — path={}", request.getRequestURI());
        ErrorResponse body = new ErrorResponse(404, "请求路径不存在: " + ex.getRequestURL(),
                request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException ex,
                                                                 HttpServletRequest request) {
        log.warn("静态资源不存在 — path={}", request.getRequestURI());
        ErrorResponse body = new ErrorResponse(404, "资源不存在", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    // ── 客户端连接断开（流式响应时客户端关闭页面等）──

    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleAsyncRequestNotUsable(AsyncRequestNotUsableException ex,
                                             HttpServletRequest request) {
        log.debug("客户端已断开连接，跳过错误响应 — path={}", request.getRequestURI());
        // 不尝试写响应体，因为连接已不可用
    }

    // ── 兜底 500 ──

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleRuntimeException(RuntimeException ex, HttpServletRequest request) {
        log.error("未预期的运行时异常 — path={}", request.getRequestURI(), ex);
        ErrorResponse body = new ErrorResponse(
                ErrorCode.INTERNAL_ERROR.getCode(), ErrorCode.INTERNAL_ERROR.getDefaultMessage(),
                request.getRequestURI());
        return ResponseEntity.internalServerError().body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(Exception ex, HttpServletRequest request) {
        log.error("未预期的系统异常 — path={}", request.getRequestURI(), ex);
        ErrorResponse body = new ErrorResponse(
                ErrorCode.INTERNAL_ERROR.getCode(), ErrorCode.INTERNAL_ERROR.getDefaultMessage(),
                request.getRequestURI());
        return ResponseEntity.internalServerError().body(body);
    }
}
