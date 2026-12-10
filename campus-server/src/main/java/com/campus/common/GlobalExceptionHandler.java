package com.campus.common;

import org.slf4j.MDC;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public R<Void> biz(BizException e) {
        return R.fail(e.getCode(), e.getMessage());
    }

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public R<Void> denied(Exception e) {
        return R.fail(BizCode.FORBIDDEN, "无权访问该资源");
    }

    @ExceptionHandler(Exception.class)
    public R<Void> sys(Exception e) {
        log.error("unhandled exception", e); // 详情仅记录服务端日志，不外泄给客户端
        return R.fail(5001, "系统繁忙，请稍后重试");
    }
}
