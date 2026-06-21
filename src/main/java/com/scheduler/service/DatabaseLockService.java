package com.scheduler.service;

import com.scheduler.model.Job;
import com.scheduler.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Database-level distributed locking using PostgreSQL pessimistic locking (FOR UPDATE).
 * No external dependencies like Redis required.
 *
 * How it works:
 * 1. Queries job with FOR UPDATE SKIP LOCKED
 * 2. Only instance that successfully acquires row lock gets the job
 * 3. Others skip to next job without waiting (SKIP LOCKED)
 * 4. Lock released when transaction commits
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseLockService {
    private final JobRepository jobRepository;

    @Value("${app.instance-id:${random.uuid}}")
    private String instanceId;

    private static final long LOCK_TIMEOUT_MS = 300000; // 5 minutes

    /**
     * Try to acquire a lock for a job using database row-level lock.
     * Returns the locked job if successful, empty if another instance holds it.
     */
    @Transactional
    public Optional<Job> acquireLock(UUID jobId) {
        try {
            Job lockedJob = jobRepository.findByIdWithLock(jobId);

            if (lockedJob != null) {
                log.debug("Lock acquired for job {} by instance {}", jobId, instanceId);
                return Optional.of(lockedJob);
            } else {
                log.debug("Could not acquire lock for job {} (held by another instance)", jobId);
                return Optional.empty();
            }
        } catch (Exception e) {
            log.warn("Error acquiring lock for job {}: {}", jobId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Update job status with next run time while holding the lock.
     * This is called within the same transaction that acquired the lock.
     */
    @Transactional
    public void updateJobWithLock(Job job, ZonedDateTime nextRunTime) {
        job.setNextRunTime(nextRunTime);
        jobRepository.save(job);
        log.debug("Updated job {} next run time to {}", job.getId(), nextRunTime);
    }

    /**
     * Release lock by committing transaction.
     * Lock is automatically released when transaction commits.
     */
    public void releaseLock(UUID jobId) {
        log.debug("Lock released for job {} on instance {}", jobId, instanceId);
        // Lock is released when transaction commits
        // No explicit action needed here
    }

    /**
     * Get instance ID for tracking which instance holds locks
     */
    public String getInstanceId() {
        return instanceId;
    }
}
