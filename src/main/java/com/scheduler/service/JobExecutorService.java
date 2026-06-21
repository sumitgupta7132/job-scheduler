package com.scheduler.service;

import com.scheduler.model.Job;
import com.scheduler.model.JobRun;
import com.scheduler.model.RunStatus;
import com.scheduler.repository.JobRunRepository;
import com.scheduler.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.UUID;

/**
 * Executes jobs with comprehensive logging and execution tracking.
 * Creates detailed execution logs for each job run.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class JobExecutorService {
    private final JobRunRepository jobRunRepository;
    private final JobRepository jobRepository;
    private final JobExecutionLogService logService;

    @Value("${app.instance-id:${random.uuid}}")
    private String instanceId;

    @Transactional
    public void execute(Job job, ZonedDateTime scheduledTime) {
        ZonedDateTime startedAt = ZonedDateTime.now();

        JobRun run = JobRun.builder()
                .id(UUID.randomUUID())
                .job(job)
                .scheduledTime(scheduledTime)
                .startedAt(startedAt)
                .status(RunStatus.RUNNING)
                .instanceId(instanceId)
                .build();

        run = jobRunRepository.save(run);
        UUID runId = run.getId();

        logService.logInfo(runId, "Job execution started on instance: " + instanceId);
        logService.logDebug(runId, "Job scheduled time: " + scheduledTime);
        logService.logDebug(runId, "Job command: " + job.getCommand());

        try {
            logService.logInfo(runId, "Executing command: " + job.getCommand());
            CommandExecutionResult result = executeCommand(job.getCommand(), runId);

            logService.logDebug(runId, "Command exit code: " + result.exitCode);
            logService.logDebug(runId, "Command output length: " + result.output.length() + " bytes");

            finishRun(run, startedAt, RunStatus.SUCCESS, null, result.output, result.exitCode);
            logService.logInfo(runId, "Job execution completed successfully");
            log.info("Job run succeeded: id={}, jobId={}, duration={}ms", runId, job.getId(), run.getDurationMs());
        } catch (Exception e) {
            String errorMessage = e.getMessage();
            if (errorMessage != null && errorMessage.length() > 2000) {
                errorMessage = errorMessage.substring(0, 2000);
            }

            logService.logError(runId, "Job execution failed: " + e.getMessage(), e);
            finishRun(run, startedAt, RunStatus.FAILED, errorMessage, null, null);
            log.error("Job run failed: id={}, jobId={}, error={}", runId, job.getId(), errorMessage, e);
        }

        updateJobLastRunTime(job);
    }

    /**
     * Execute command and capture output with detailed logging
     */
    private CommandExecutionResult executeCommand(String command, UUID runId) throws Exception {
        logService.logDebug(runId, "Creating process for command execution");

        ProcessBuilder pb = new ProcessBuilder("sh", "-c", command);
        pb.redirectErrorStream(true);

        Process proc = pb.start();
        logService.logDebug(runId, "Process started");

        String output = new String(proc.getInputStream().readAllBytes());
        int exitCode = proc.waitFor();

        if (exitCode != 0) {
            logService.logWarn(runId, "Command exited with non-zero code: " + exitCode);
            logService.logWarn(runId, "Command output: " + (output.isEmpty() ? "[no output]" : output));
            throw new RuntimeException("Command failed with exit code " + exitCode + ": " + output);
        }

        if (!output.isEmpty()) {
            logService.logDebug(runId, "Command output: " + output);
        }

        return new CommandExecutionResult(exitCode, output);
    }

    /**
     * Finish job execution and persist results
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void finishRun(JobRun run, ZonedDateTime startedAt, RunStatus status, String errorMessage,
                            String executionOutput, Integer exitCode) {
        ZonedDateTime finishedAt = ZonedDateTime.now();
        long durationMs = java.time.temporal.ChronoUnit.MILLIS.between(startedAt, finishedAt);

        run.setFinishedAt(finishedAt);
        run.setDurationMs(durationMs);
        run.setStatus(status);
        run.setErrorMessage(errorMessage);
        run.setExecutionOutput(executionOutput);
        run.setExitCode(exitCode);
        run.setLogLevel("INFO");

        jobRunRepository.save(run);
    }

    /**
     * Update job with last run time and counters
     */
    @Transactional
    protected void updateJobLastRunTime(Job job) {
        job.setLastRunTime(ZonedDateTime.now());
        jobRepository.save(job);
    }

    /**
     * Result of command execution
     */
    private static class CommandExecutionResult {
        int exitCode;
        String output;

        CommandExecutionResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }
}
