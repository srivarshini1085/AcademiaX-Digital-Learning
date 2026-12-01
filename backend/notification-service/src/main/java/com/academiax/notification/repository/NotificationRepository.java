package com.academiax.notification.repository;

import com.academiax.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Notification> findByUserIdAndReadStatusFalseOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndReadStatusFalse(Long userId);

    @Query("SELECT COUNT(n) FROM Notification n WHERE n.userId = :userId AND n.readStatus = false")
    long countUnreadByUser(@Param("userId") Long userId);

    @Query("SELECT n FROM Notification n WHERE (:userId IS NULL OR n.userId = :userId) " +
            "AND (:readStatus IS NULL OR n.readStatus = :readStatus) " +
            "AND (:keyword IS NULL OR :keyword = '' OR LOWER(n.title) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(n.message) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<Notification> searchNotifications(@Param("userId") Long userId,
                                          @Param("readStatus") Boolean readStatus,
                                          @Param("keyword") String keyword,
                                          Pageable pageable);

    @Modifying
    @Query("UPDATE Notification n SET n.readStatus = true WHERE n.userId = :userId")
    void markAllAsRead(@Param("userId") Long userId);
}

