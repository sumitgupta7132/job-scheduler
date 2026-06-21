package com.scheduler.service;

import com.cronutils.builder.CronBuilder;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinition;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.parser.CronParser;
import com.scheduler.dto.CreateJobRequest;
import com.scheduler.dto.JobResponse;
import com.scheduler.dto.UpdateJobRequest;
import com.scheduler.exception.InvalidCronException;
import com.scheduler.exception.JobNotFoundException;
import com.scheduler.model.Job;
import com.scheduler.model.JobStatus;
import com.scheduler.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class JobService {
    private final JobRepository jobRepository;
    private CronParser cronParser;

    public void init() {
        CronDefinition def = CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX);
        this.cronParser = new CronParser(def);
    }

    private void validateCron(String expression) {
        try {
            cronParser.parse(expression).validate();
        } catch (IllegalArgumentException e) {
            throw new InvalidCronException("Invalid cron expression: " + e.getMessage(), e);
        }
    }

    private ZonedDateTime computeNextRunTime(String expression) {
        try {
            var executionTime = com.cronutils.model.time.ExecutionTime.forCron(cronParser.parse(expression));
            return executionTime.nextExecution(ZonedDateTime.now())
                    .orElseThrow(() -> new InvalidCronException("Cron expression has no future execution: " + expression));
        } catch (IllegalArgumentException e) {
            throw new InvalidCronException("Invalid cron expression: " + e.getMessage(), e);
        }
    }

    @Transactional
    public JobResponse createJob(CreateJobRequest request) {
        validateCron(request.getCronExpression());

        if (jobRepository.findByName(request.getName()).isPresent()) {
            throw new IllegalArgumentException("Job with name '" + request.getName() + "' already exists");
        }

        ZonedDateTime nextRunTime = computeNextRunTime(request.getCronExpression());

        Job job = Job.builder()
                .name(request.getName())
                .description(request.getDescription())
                .cronExpression(request.getCronExpression())
                .command(request.getCommand())
                .status(JobStatus.ACTIVE)
                .nextRunTime(nextRunTime)
                .build();

        Job saved = jobRepository.save(job);
        return JobResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> findAll() {
        return jobRepository.findAll().stream()
                .map(JobResponse::from)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public JobResponse findById(UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));
        return JobResponse.from(job);
    }

    @Transactional
    public JobResponse updateJob(UUID id, UpdateJobRequest request) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));

        validateCron(request.getCronExpression());

        job.setName(request.getName());
        job.setDescription(request.getDescription());
        job.setCronExpression(request.getCronExpression());
        job.setCommand(request.getCommand());
        job.setNextRunTime(computeNextRunTime(request.getCronExpression()));

        Job updated = jobRepository.save(job);
        return JobResponse.from(updated);
    }

    @Transactional
    public void deleteJob(UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));
        jobRepository.delete(job);
    }

    @Transactional
    public JobResponse activate(UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));
        job.setStatus(JobStatus.ACTIVE);
        Job updated = jobRepository.save(job);
        return JobResponse.from(updated);
    }

    @Transactional
    public JobResponse deactivate(UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));
        job.setStatus(JobStatus.INACTIVE);
        Job updated = jobRepository.save(job);
        return JobResponse.from(updated);
    }

    @Transactional
    public JobResponse triggerJob(UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new JobNotFoundException(id));
        return JobResponse.from(job);
    }
}
