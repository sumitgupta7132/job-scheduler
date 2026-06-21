package com.scheduler.repository;

import com.scheduler.model.Job;
import jakarta.annotation.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JobRepository extends JpaRepository<Job, UUID> {
    /**
     * Find all active jobs that are due for execution
     */
    @Query("SELECT j FROM Job j WHERE j.status = 'ACTIVE' AND j.nextRunTime <= :now")
    List<Job> findJobsDue(@Param("now") ZonedDateTime now);

    /**
     * Find job by name
     */
    Optional<Job> findByName(String name);

    /**
     * Find job with pessimistic WRITE lock (FOR UPDATE).
     * Only one instance can hold this lock at a time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM Job j WHERE j.id = :jobId")
    @Nullable
    Job findByIdWithLock(@Param("jobId") UUID jobId);
}
