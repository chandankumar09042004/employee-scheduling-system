package com.shiftflow.controller;

import com.shiftflow.security.AccessControlService;
import com.shiftflow.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/events")
@Tag(name = "Real-Time Events", description = "Server-Sent Events stream for live schedule updates and notifications")
public class EventStreamController {

    private final NotificationService notificationService;
    private final AccessControlService accessControl;

    public EventStreamController(NotificationService notificationService, AccessControlService accessControl) {
        this.notificationService = notificationService;
        this.accessControl = accessControl;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to real-time schedule and notification SSE stream")
    public SseEmitter stream() {
        Long userId = accessControl.currentPrincipal().getUserId();
        return notificationService.subscribe(userId);
    }
}
