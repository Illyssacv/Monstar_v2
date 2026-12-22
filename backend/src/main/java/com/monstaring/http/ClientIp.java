package com.monstaring.http;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;

/** Xác định IP của khách để giới hạn số lượt, kể cả khi backend đứng sau reverse proxy. */
final class ClientIp {

    private ClientIp() {}

    /**
     * Chỉ tin X-Forwarded-For khi request đến từ proxy đã khai báo, và đọc từ phải sang trái:
     * proxy nối IP thật vào cuối, còn phần bên trái do người gửi tự điền được.
     *
     * @param remote       địa chỉ kết nối trực tiếp tới backend
     * @param forwardedFor các header X-Forwarded-For (rỗng nếu không có)
     * @param trusted      địa chỉ các proxy tin cậy
     */
    static String resolve(String remote, Enumeration<String> forwardedFor, Set<String> trusted) {
        String ip = normalize(remote.split("%")[0]);
        if (forwardedFor.hasMoreElements() && trusted.contains(ip)) {
            List<String> chain = Arrays.asList(String.join(",", Collections.list(forwardedFor)).split(","));
            for (int i = chain.size() - 1; i >= 0 && trusted.contains(ip); i--) {
                String hop = normalize(chain.get(i).trim());
                if (hop == null) break;
                ip = hop;
            }
        }
        return groupIpv6(ip);
    }

    /** "::ffff:1.2.3.4" và "1.2.3.4" là một; trả null nếu không phải địa chỉ IP. */
    static String normalize(String s) {
        // Lọc ký tự trước để getByName không bao giờ đi tra DNS theo nội dung header
        if (!s.matches("[0-9.]+") && !(s.contains(":") && s.matches("[0-9a-fA-F:.]+"))) return null;
        try {
            return InetAddress.getByName(s).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /** Một thuê bao IPv6 thường có cả dải /64, nên gộp cả dải để không né được bằng cách đổi địa chỉ. */
    private static String groupIpv6(String ip) {
        if (!ip.contains(":")) return ip;
        String[] groups = ip.split(":");       // getHostAddress luôn trả đủ 8 nhóm
        return String.join(":", Arrays.copyOf(groups, 4)) + "::/64";
    }
}
