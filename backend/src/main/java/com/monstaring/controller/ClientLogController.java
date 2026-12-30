package com.monstaring.controller;

import com.monstaring.dto.ClientLogRequest;
import com.monstaring.http.ClientLogs;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Nhận lỗi từ hai web. Công khai vì lỗi có thể xảy ra trước khi đăng nhập, nên có giới hạn số lượt riêng. */
@RestController
@RequestMapping("/api/shop/logs")
public class ClientLogController {

    private final ClientLogs logs;

    public ClientLogController(ClientLogs logs) { this.logs = logs; }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void write(@RequestBody ClientLogRequest body, HttpServletRequest request) {
        logs.write(body, request);
    }
}
