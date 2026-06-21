package com.scheduler.service;

import com.scheduler.model.JobExecutionLog;
import com.scheduler.repository.JobExecutionLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Service for logging detailed job execution information.
 * Captures step-by-step logs, output, errors, and stack traces.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class JobExecutionLogService {
    private final JobExecutionLogRepository logRepository;

    /**
     * Log an information message
     */
    public void logInfo(UUID jobExecutionId, String message) {
        createLog(jobExecutionId, JobExecutionLog.LogLevel.INFO, message);
    }

    /**
     * Log a debug message
     */
    public void logDebug(UUID jobExecutionId, String message) {
        createLog(jobExecutionId, JobExecutionLog.LogLevel.DEBUG, message);
    }

    /**
     * Log a warning message
     */
    public void logWarn(UUID jobExecutionId, String message) {
        createLog(jobExecutionId, JobExecutionLog.LogLevel.WARN, message);
    }

    /**
     * Log an error message with exception details
     */
    public void logError(UUID jobExecutionId, String message, Exception e) {
        String errorLog = message + "\n" + getStackTrace(e);
        createLog(jobExecutionId, JobExecutionLog.LogLevel.ERROR, errorLog);
    }

    /**
     * Log with custom log level
     */
    public void log(UUID jobExecutionId, String logLevelStr, String message) {
        try {
            JobExecutionLog.LogLevel level = JobExecutionLog.LogLevel.valueOf(logLevelStr.toUpperCase());
            createLog(jobExecutionId, level, message);
        } catch (Exception e) {
            log.warn("Invalid log level: {}, defaulting to INFO", logLevelStr);
            createLog(jobExecutionId, JobExecutionLog.LogLevel.INFO, message);
        }
    }

    /**
     * Internally create a log entry
     */
    private void createLog(UUID jobExecutionId, JobExecutionLog.LogLevel logLevel, String message) {
        try {
            JobExecutionLog executionLog = JobExecutionLog.builder()
                    .jobExecutionId(jobExecutionId)
                    .logLevel(logLevel)
                    .logMessage(message)
                    .build();

            logRepository.save(executionLog);
        } catch (Exception e) {
            log.warn("Failed to persist execution log for jobExecutionId {}: {}", jobExecutionId, e.getMessage());
        }
    }

    /**
     * Convert exception stack trace to string
     */
    private String getStackTrace(Exception e) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.getClass().getName()).append(": ").append(e.getMessage()).append("\n");

        for (StackTraceElement element : e.getStackTrace()) {
            sb.append("\tat ").append(element.toString()).append("\n");
        }

        if (e.getCause() != null) {
            sb.append("Caused by: ").append(getStackTrace((Exception) e.getCause()));
        }

        return sb.toString();
    }
}
