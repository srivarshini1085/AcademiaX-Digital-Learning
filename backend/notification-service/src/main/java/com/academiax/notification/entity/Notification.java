package com.academiax.notification.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notification_user_created", columnList = "userId, createdAt"),
        @Index(name = "idx_notification_user_read", columnList = "userId, readStatus")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Notification extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(nullable = false)
    private String type; // e.g. SEAT_HELD, PAYMENT_CONFIRMED, WAITLIST_PROMOTED, EXPIRED, CANCELLED

    @Column(name = "read_status", nullable = false)
    @Builder.Default
    private Boolean readStatus = false;

}

