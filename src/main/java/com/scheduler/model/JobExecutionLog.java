package com.scheduler.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;
import java.util.UUID;

@Entity
@Table(name = "job_execution_logs", indexes = {
        @Index(name = "idx_execution_logs_job_id", columnList = "job_execution_id"),
        @Index(name = "idx_execution_logs_timestamp", columnList = "timestamp DESC"),
        @Index(name = "idx_execution_logs_level", columnList = "log_level")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobExecutionLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private UUID jobExecutionId;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private LogLevel logLevel;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String logMessage;

    @Column(nullable = false)
    private ZonedDateTime timestamp;

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = ZonedDateTime.now();
        }
    }

    public enum LogLevel {
        DEBUG, INFO, WARN, ERROR
    }
}
