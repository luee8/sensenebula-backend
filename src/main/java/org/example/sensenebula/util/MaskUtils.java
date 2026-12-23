package org.example.sensenebula.util;

/**
 * 敏感字段脱敏工具。
 */
public final class MaskUtils {

    private MaskUtils() {
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 8) {
            return idCard;
        }
        return idCard.substring(0, 3) + "********" + idCard.substring(idCard.length() - 4);
    }
}
