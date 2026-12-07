package com.monstaring;

import com.monstaring.config.AppConfig;

/**
 * Điểm khởi động standalone nếu muốn chạy riêng backend HTTP server.
 */
public class Main {
    public static void main(String[] args) throws Exception {
        BackendServer.start(new AppConfig());
        Runtime.getRuntime().addShutdownHook(new Thread(BackendServer::stop));
    }
}
