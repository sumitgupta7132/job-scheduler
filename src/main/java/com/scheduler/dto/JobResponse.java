package com.scheduler.dto;

import com.scheduler.model.Job;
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
public class JobResponse {
    private UUID id;
    private String name;
    private String description;
    private String cronExpression;
    private String command;
    private String status;
    private ZonedDateTime nextRunTime;
    private ZonedDateTime lastRunTime;
    private ZonedDateTime createdAt;
    private ZonedDateTime updatedAt;

    public static JobResponse from(Job job) {
        return JobResponse.builder()
                .id(job.getId())
                .name(job.getName())
                .description(job.getDescription())
                .cronExpression(job.getCronExpression())
                .command(job.getCommand())
                .status(job.getStatus().toString())
                .nextRunTime(job.getNextRunTime())
                .lastRunTime(job.getLastRunTime())
                .createdAt(job.getCreatedAt())
                .updatedAt(job.getUpdatedAt())
                .build();
    }
}
