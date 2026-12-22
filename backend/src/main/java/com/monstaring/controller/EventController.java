package com.monstaring.controller;

import com.monstaring.live.LiveUpdates;
import com.monstaring.security.Session;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Luồng sự kiện "dữ liệu vừa đổi" cho web nhân viên và app JavaFX. */
@RestController
@RequestMapping("/api/events")
@PreAuthorize("hasRole('ASSISTANT')")
public class EventController {

    private final LiveUpdates live;

    public EventController(LiveUpdates live) { this.live = live; }

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@AuthenticationPrincipal Session session, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no");   // nginx: chuyển tiếp ngay, không gom lại
        return live.subscribe(session.token());
    }
}
