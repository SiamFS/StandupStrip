package com.siamcode.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "weekly_summaries", uniqueConstraints = @UniqueConstraint(name = "uk_weekly_summaries_team_week", columnNames = {"team_id", "week_start_date"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WeeklySummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    @Column(nullable = false)
    private LocalDate weekStartDate;

    @Column(nullable = false)
    private LocalDate weekEndDate;

    @Column(columnDefinition = "TEXT")
    private String summaryText;

    @Column(nullable = false)
    private boolean sentToOwner = false;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Model that wrote the summary, "template" for the built-in template, null for older rows. */
    @Column
    private String aiModel;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
