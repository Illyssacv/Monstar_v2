package com.monstaring.http;

/** Che những thứ không được vào log. */
final class LogText {

    private LogText() {}

    /** Mã theo dõi đơn (ai có là xem được đơn), token và số điện thoại. */
    static String hideSecrets(String s) {
        return s.replaceAll("[A-Za-z0-9_-]{32,}", "***").replaceAll("(?<!\\d)0\\d{9,10}(?!\\d)", "0*********");
    }

    static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max) + "..."; }
}
