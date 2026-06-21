package com.scheduler.repository;

import com.scheduler.model.JobRun;
import com.scheduler.model.RunStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface JobRunRepository extends JpaRepository<JobRun, UUID> {
    List<JobRun> findByJobIdOrderByScheduledTimeDesc(UUID jobId, Pageable pageable);

    List<JobRun> findAllByOrderByScheduledTimeDesc(Pageable pageable);

    boolean existsByJobIdAndStatus(UUID jobId, RunStatus status);
}
