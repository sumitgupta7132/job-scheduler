package com.scheduler.dto;

import com.scheduler.model.JobRun;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobRunResponse {
    private UUID id;
    private UUID jobId;
    private String jobName;
    private ZonedDateTime scheduledTime;
    private ZonedDateTime startedAt;
    private ZonedDateTime finishedAt;
    private Long durationMs;
    private String status;
    private String errorMessage;
    private String executionOutput;
    private Integer exitCode;
    private String instanceId;

    public static JobRunResponse from(JobRun run) {
        return JobRunResponse.builder()
                .id(run.getId())
                .jobId(run.getJob().getId())
                .jobName(run.getJob().getName())
                .scheduledTime(run.getScheduledTime())
                .startedAt(run.getStartedAt())
                .finishedAt(run.getFinishedAt())
                .durationMs(run.getDurationMs())
                .status(run.getStatus().toString())
                .errorMessage(run.getErrorMessage())
                .executionOutput(run.getExecutionOutput())
                .exitCode(run.getExitCode())
                .instanceId(run.getInstanceId())
                .build();
    }
}
