package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.Notification;
import com.itvedant.atmos.Repo.NotificationRepository;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Objects;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository notificationRepository;



    // Must never break what caused it, such as a paid booking: no owner means no notice, and long texts are cut
    public void createNotification(Long userId, String message, String type) {
        if (userId == null) return;
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setMessage(message.length() > 255 ? message.substring(0, 252) + "..." : message);
        notification.setType(type);
        notificationRepository.save(notification);
    }

    public List<Notification> getNotificationsForUser(Long userId) {
        return notificationRepository.findTop50ByUserIdOrderByCreatedAtDescIdDesc(Objects.requireNonNull(userId));
    }

    public void markAsRead(Long notificationId) {
        Notification n = notificationRepository.findById(Objects.requireNonNull(notificationId))
                .orElseThrow(() -> new RuntimeException("Notification not found"));
        com.itvedant.atmos.security.CurrentUser.requireOwner(n.getUserId());
        n.setIsRead(true);
        notificationRepository.save(n);
    }

    @org.springframework.transaction.annotation.Transactional
    public void markAllAsRead(Long userId) {
        notificationRepository.markAllRead(Objects.requireNonNull(userId));
    }

    public Long getUnreadCount(Long userId) {
        return notificationRepository.countByUserIdAndIsReadFalse(Objects.requireNonNull(userId));
    }
}
