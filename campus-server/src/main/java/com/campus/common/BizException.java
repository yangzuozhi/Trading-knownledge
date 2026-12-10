package com.campus.common;

/** 业务异常：code 分段 A1xxx参数 / A2xxx权限 / B1xxx业务 / S1xxx系统 */
public class BizException extends RuntimeException {
    private final int code;
    public BizException(int code, String msg) { super(msg); this.code = code; }
    public int getCode() { return code; }
}
