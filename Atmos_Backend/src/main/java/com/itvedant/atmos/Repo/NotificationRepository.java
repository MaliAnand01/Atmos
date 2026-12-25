package com.itvedant.atmos.Repo;

import com.itvedant.atmos.Entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop50ByUserIdOrderByCreatedAtDescIdDesc(Long userId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE Notification n SET n.isRead = true WHERE n.userId = :userId AND n.isRead = false")
    int markAllRead(@org.springframework.data.repository.query.Param("userId") Long userId);
    void deleteByUserId(Long userId);
    Long countByUserIdAndIsReadFalse(Long userId);
}
