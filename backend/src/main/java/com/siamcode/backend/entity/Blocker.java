package com.siamcode.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "blockers", uniqueConstraints = @UniqueConstraint(name = "uk_blockers_standup", columnNames = "standup_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Blocker {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    private Long standupId;

    @Column(nullable = false)
    private Long reportedByUserId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String text;

    @Column(nullable = false)
    private LocalDate reportedOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BlockerStatus status = BlockerStatus.OPEN;

    private LocalDateTime resolvedAt;

    private Long resolvedByUserId;

    @Column(length = 500)
    private String resolutionNote;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
