package org.example.sensenebula.security;

/**
 * 认证信息在 HTTP 请求属性中的 key。
 */
public final class AuthAttributes {
    public static final String CURRENT_USER = "AUTH_CURRENT_USER";
    /** 当前请求解析出的原始 JWT，供登出/改密时撤销。 */
    public static final String CURRENT_TOKEN = "AUTH_CURRENT_TOKEN";

    private AuthAttributes() {
    }
}
