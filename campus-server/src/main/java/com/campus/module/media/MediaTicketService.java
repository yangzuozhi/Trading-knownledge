package com.campus.module.media;

import com.campus.common.BizCode;
import com.campus.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 媒体访问票据（短期签名 URL）。
 *
 * <p>为什么需要：素材原件存放在 MinIO 私有桶，浏览器里的 {@code <img>/<video>/<iframe>}
 * 无法携带 Authorization 头。这里用 HMAC-SHA256 签一个短时效票据，拼在 URL 上，
 * 既能直出流媒体（支持 Range 拖动），又不会把私有素材变成永久公开链接。</p>
 */
@Service
public class MediaTicketService {

    /** 票据有效期（秒）：够看完一段讲解，过期后重新取票即可 */
    private static final long TTL_SECONDS = 2 * 60 * 60;

    private final byte[] secret;

    public MediaTicketService(@Value("${campus.jwt.secret}") String jwtSecret) {
        this.secret = jwtSecret.getBytes(StandardCharsets.UTF_8);
    }

    /** 生成票据：kind=material|work，variant=content|preview */
    public String issue(String kind, long id, String variant) {
        long exp = System.currentTimeMillis() / 1000 + TTL_SECONDS;
        String payload = kind + ":" + id + ":" + variant + ":" + exp;
        return b64(payload) + "." + sign(payload);
    }

    /** 校验票据，返回有效期剩余秒数；非法直接抛 403 */
    public void verify(String ticket, String kind, long id, String variant) {
        if (ticket == null || ticket.isBlank() || !ticket.contains(".")) {
            throw new BizException(BizCode.FORBIDDEN, "预览链接已失效，请重新打开");
        }
        String[] parts = ticket.split("\\.", 2);
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new BizException(BizCode.FORBIDDEN, "预览链接格式错误");
        }
        if (!sign(payload).equals(parts[1])) {
            throw new BizException(BizCode.FORBIDDEN, "预览链接签名不匹配");
        }
        String[] f = payload.split(":");
        if (f.length != 4) throw new BizException(BizCode.FORBIDDEN, "预览链接内容异常");
        if (!f[0].equals(kind) || !f[1].equals(String.valueOf(id)) || !f[2].equals(variant)) {
            throw new BizException(BizCode.FORBIDDEN, "预览链接与目标不匹配");
        }
        long exp = Long.parseLong(f[3]);
        if (exp < System.currentTimeMillis() / 1000) {
            throw new BizException(BizCode.FORBIDDEN, "预览链接已过期，请重新打开");
        }
    }

    private String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            throw new BizException(BizCode.PARAM_ERROR, "票据签名失败");
        }
    }
}
