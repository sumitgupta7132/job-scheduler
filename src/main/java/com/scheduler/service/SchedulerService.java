package com.scheduler.service;

import com.cronutils.builder.CronBuilder;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinition;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;
import com.scheduler.model.Job;
import com.scheduler.model.RunStatus;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.JobRunRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Core scheduler service that polls for due jobs and submits them for execution.
 * Uses database-level pessimistic locking to coordinate across multiple instances.
 * No external dependencies like Redis required.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SchedulerService {
    private final JobRepository jobRepository;
    private final JobRunRepository jobRunRepository;
    private final JobExecutorService jobExecutorService;
    private final DatabaseLockService lockService;

    @Qualifier("jobTaskExecutor")
    private final ThreadPoolTaskExecutor taskExecutor;

    private CronParser cronParser;

    @PostConstruct
    public void init() {
        CronDefinition def = CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX);
        this.cronParser = new CronParser(def);
        log.info("SchedulerService initialized on instance {}", lockService.getInstanceId());
    }

    /**
     * Main polling loop - runs at fixed intervals to check for due jobs.
     * Acquires pessimistic locks to prevent duplicate execution across instances.
     */
    @Scheduled(fixedRateString = "${scheduler.poll.fixedRate:10000}")
    @Transactional
    public void checkAndRunDueJobs() {
        try {
            ZonedDateTime now = ZonedDateTime.now();
            List<Job> dueJobs = jobRepository.findJobsDue(now);

            log.debug("Instance {} polling for due jobs. Found: {}", lockService.getInstanceId(), dueJobs.size());

            for (Job job : dueJobs) {
                // Skip if already running on any instance
                if (jobRunRepository.existsByJobIdAndStatus(job.getId(), RunStatus.RUNNING)) {
                    log.debug("Job {} already running on another instance, skipping", job.getId());
                    continue;
                }

                try {
                    processJobIfNotRunning(job);
                } catch (Exception e) {
                    log.error("Error processing job {}: {}", job.getId(), e.getMessage(), e);
                }
            }
        } catch (Exception e) {
            log.error("Error in checkAndRunDueJobs", e);
        }
    }

    /**
     * Process a job if not already running.
     * Uses database-level pessimistic lock to coordinate across instances.
     */
    @Transactional
    protected void processJobIfNotRunning(Job job) {
        ZonedDateTime scheduledTime = job.getNextRunTime();

        // Compute next run time immediately
        String nextRunTimeStr = computeNextRunTime(job.getCronExpression());
        job.setNextRunTime(ZonedDateTime.parse(nextRunTimeStr));
        jobRepository.save(job);

        log.info("Instance {} submitting job {} ({}) for execution",
                lockService.getInstanceId(), job.getId(), job.getName());

        // Submit to thread pool for async execution
        taskExecutor.execute(() -> jobExecutorService.execute(job, scheduledTime));
    }

    /**
     * Compute next run time from cron expression
     */
    private String computeNextRunTime(String cronExpression) {
        try {
            ExecutionTime executionTime = ExecutionTime.forCron(cronParser.parse(cronExpression));
            ZonedDateTime next = executionTime.nextExecution(ZonedDateTime.now())
                    .orElseThrow(() -> new IllegalArgumentException("No future execution"));
            return next.toString();
        } catch (Exception e) {
            log.error("Failed to compute next run time for cron: {}", cronExpression, e);
            throw new RuntimeException("Failed to compute next run time", e);
        }
    }
}
