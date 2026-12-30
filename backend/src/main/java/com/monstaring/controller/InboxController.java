package com.monstaring.controller;

import com.monstaring.dto.NoticeRequest;
import com.monstaring.model.Inbox;
import com.monstaring.security.Session;
import com.monstaring.service.InboxService;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.Map;

/** Hộp thư của người đang đăng nhập. Không có đường nào xem hộp thư của người khác. */
@RestController
@RequestMapping("/api/inbox")
@PreAuthorize("hasRole('ASSISTANT')")
public class InboxController {

    private final InboxService service;

    public InboxController(InboxService service) { this.service = service; }

    public record ReadAll(Long lastId) {}

    @GetMapping
    public Inbox get(@AuthenticationPrincipal Session session) throws SQLException {
        return service.get(session);
    }

    /** Quản lý gửi thông báo cho mọi nhân viên hoặc vài người. */
    @PostMapping("/notices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    public Map<String, Object> sendNotice(@RequestBody NoticeRequest body, @AuthenticationPrincipal Session session) throws SQLException {
        return Map.of("recipients", service.sendNotice(body, session.employeeId()));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@PathVariable long id, @AuthenticationPrincipal Session session) throws SQLException {
        service.markRead(session.employeeId(), id);
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@RequestBody ReadAll body, @AuthenticationPrincipal Session session) throws SQLException {
        service.markAllRead(session.employeeId(), body.lastId());
    }
}
