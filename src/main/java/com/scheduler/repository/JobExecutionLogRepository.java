package com.scheduler.repository;

import com.scheduler.model.JobExecutionLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface JobExecutionLogRepository extends JpaRepository<JobExecutionLog, Long> {

    /**
     * Find all logs for a specific job execution, ordered by timestamp
     */
    List<JobExecutionLog> findByJobExecutionIdOrderByTimestampAsc(UUID jobExecutionId);

    /**
     * Find logs for a job execution with pagination
     */
    Page<JobExecutionLog> findByJobExecutionIdOrderByTimestampDesc(UUID jobExecutionId, Pageable pageable);

    /**
     * Find error logs for a specific job execution
     */
    @Query("SELECT l FROM JobExecutionLog l WHERE l.jobExecutionId = :jobExecutionId AND l.logLevel IN ('ERROR', 'WARN') ORDER BY l.timestamp DESC")
    List<JobExecutionLog> findErrorLogsForExecution(UUID jobExecutionId);

    /**
     * Find logs by level for a job execution
     */
    List<JobExecutionLog> findByJobExecutionIdAndLogLevelOrderByTimestampDesc(UUID jobExecutionId, JobExecutionLog.LogLevel logLevel);

    /**
     * Find logs created after a certain timestamp
     */
    List<JobExecutionLog> findByTimestampAfterOrderByTimestampDesc(ZonedDateTime timestamp);

    /**
     * Count logs by level for a job execution
     */
    long countByJobExecutionIdAndLogLevel(UUID jobExecutionId, JobExecutionLog.LogLevel logLevel);
}
