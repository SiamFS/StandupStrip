package com.siamcode.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "blocker_theme_reports", uniqueConstraints = @UniqueConstraint(name = "uk_blocker_theme_reports_team", columnNames = "team_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlockerThemeReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    @Column(nullable = false, length = 64)
    private String fingerprint;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String themesJson;

    private String aiModel;

    @Column(nullable = false)
    private int blockerCount;

    @Column(nullable = false)
    private LocalDateTime generatedAt;
}
