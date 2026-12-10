package com.campus.common;

/** 统一响应体：{ code, message, data, traceId } */
public class R<T> {
    private int code;          // 0成功; A1xxx参数; A2xxx权限; B1xxx业务; S1xxx系统
    private String message;
    private T data;
    private String traceId;

    public static <T> R<T> ok(T data) { return build(0, "ok", data); }
    public static <T> R<T> fail(int code, String msg) { return build(code, msg, null); }
    private static <T> R<T> build(int c, String m, T d) {
        R<T> r = new R<>(); r.code = c; r.message = m; r.data = d;
        r.traceId = org.slf4j.MDC.get("traceId"); return r;
    }
    public int getCode() { return code; }
    public String getMessage() { return message; }
    /** 前端约定字段名 msg，保留同上语义 */
    public String getMsg() { return message; }
    public T getData() { return data; }
    public String getTraceId() { return traceId; }
}
