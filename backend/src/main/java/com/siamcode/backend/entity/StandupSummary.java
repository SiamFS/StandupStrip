package com.siamcode.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "standup_summaries", uniqueConstraints = @UniqueConstraint(name = "uk_standup_summaries_team_date", columnNames = {"team_id", "date"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StandupSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    @Column(nullable = false)
    private LocalDate date;

    @Column(columnDefinition = "TEXT")
    private String summaryText;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private boolean generatedByAi;

    /** Model that wrote the summary, "template" for the built-in template, null for older rows. */
    @Column
    private String aiModel;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
