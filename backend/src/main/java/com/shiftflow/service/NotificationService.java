package com.shiftflow.service;

import com.shiftflow.dto.DashboardDtos;
import com.shiftflow.entity.Notification;
import com.shiftflow.entity.User;
import com.shiftflow.entity.enums.NotificationType;
import com.shiftflow.exception.ForbiddenException;
import com.shiftflow.exception.ResourceNotFoundException;
import com.shiftflow.mapper.EntityMapper;
import com.shiftflow.repository.NotificationRepository;
import com.shiftflow.repository.UserRepository;
import com.shiftflow.security.AccessControlService;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EntityMapper mapper;
    private final AccessControlService accessControl;
    private final SimpMessagingTemplate messagingTemplate;

    private final Map<Long, List<SseEmitter>> emittersByUser = new ConcurrentHashMap<>();

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               EntityMapper mapper,
                               AccessControlService accessControl,
                               SimpMessagingTemplate messagingTemplate) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.mapper = mapper;
        this.accessControl = accessControl;
        this.messagingTemplate = messagingTemplate;
    }

    public SseEmitter subscribe(Long userId) {
        SseEmitter emitter = new SseEmitter(30 * 60 * 1000L);
        emittersByUser.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable cleanup = () -> {
            List<SseEmitter> list = emittersByUser.get(userId);
            if (list != null) {
                list.remove(emitter);
            }
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data(Map.of("status", "connected", "userId", userId)));
        } catch (IOException ignored) {
            cleanup.run();
        }
        return emitter;
    }

    @Transactional
    public void notifyUser(Long userId, String title, String message, NotificationType type,
                           String referenceType, Long referenceId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setNotificationType(type);
        notification.setReferenceType(referenceType);
        notification.setReferenceId(referenceId);
        notification.setIsRead(false);
        Notification saved = notificationRepository.save(notification);

        DashboardDtos.NotificationResponse dto = mapper.toNotificationResponse(saved);
        pushEvent(userId, "notification", dto);
        try {
            messagingTemplate.convertAndSend("/topic/user." + userId + ".notifications", dto);
        } catch (Exception ignored) {
        }
    }

    public void pushScheduleUpdateEvent(Long userId, String eventType, Object payload) {
        pushEvent(userId, eventType, payload);
        try {
            messagingTemplate.convertAndSend("/topic/user." + userId + ".schedule", payload);
        } catch (Exception ignored) {
        }
    }

    private void pushEvent(Long userId, String eventName, Object data) {
        List<SseEmitter> list = emittersByUser.get(userId);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(data));
            } catch (IOException ex) {
                list.remove(emitter);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<DashboardDtos.NotificationResponse> getMyNotifications() {
        Long userId = accessControl.currentPrincipal().getUserId();
        return notificationRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(mapper::toNotificationResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public long getMyUnreadCount() {
        Long userId = accessControl.currentPrincipal().getUserId();
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public DashboardDtos.NotificationResponse markRead(Long id) {
        Long userId = accessControl.currentPrincipal().getUserId();
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (!n.getUser().getId().equals(userId)) {
            throw new ForbiddenException("Cannot modify another user's notification");
        }
        n.setIsRead(true);
        return mapper.toNotificationResponse(notificationRepository.save(n));
    }

    @Transactional
    public int markAllRead() {
        Long userId = accessControl.currentPrincipal().getUserId();
        return notificationRepository.markAllReadForUser(userId);
    }
}
