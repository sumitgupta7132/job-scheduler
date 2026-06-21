package com.scheduler.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;

    @InjectMocks
    private JobService jobService;

    private UUID testJobId;

    @BeforeEach
    void setUp() {
        jobService.init();
        testJobId = UUID.randomUUID();
    }

    @Test
    void testCreateJob_ValidCron_SavesAndComputesNextRunTime() {
        CreateJobRequest request = new CreateJobRequest();
        request.setName("test-job");
        request.setDescription("A test job");
        request.setCronExpression("0 9 * * *");
        request.setCommand("echo hello");

        when(jobRepository.findByName("test-job")).thenReturn(Optional.empty());

        Job jobToSave = Job.builder()
                .name("test-job")
                .description("A test job")
                .cronExpression("0 9 * * *")
                .command("echo hello")
                .build();

        Job savedJob = Job.builder()
                .id(testJobId)
                .name("test-job")
                .description("A test job")
                .cronExpression("0 9 * * *")
                .command("echo hello")
                .status(JobStatus.ACTIVE)
                .nextRunTime(ZonedDateTime.now().plusDays(1))
                .createdAt(ZonedDateTime.now())
                .updatedAt(ZonedDateTime.now())
                .build();

        when(jobRepository.save(any(Job.class))).thenReturn(savedJob);

        JobResponse response = jobService.createJob(request);

        assertNotNull(response);
        assertEquals(testJobId, response.getId());
        assertEquals("test-job", response.getName());
        assertNotNull(response.getNextRunTime());
        verify(jobRepository).save(any(Job.class));
    }

    @Test
    void testCreateJob_InvalidCron_ThrowsInvalidCronException() {
        CreateJobRequest request = new CreateJobRequest();
        request.setName("test-job");
        request.setCronExpression("invalid-cron");
        request.setCommand("echo hello");

        assertThrows(InvalidCronException.class, () -> jobService.createJob(request));
        verify(jobRepository, never()).save(any(Job.class));
    }

    @Test
    void testCreateJob_DuplicateName_ThrowsIllegalArgumentException() {
        CreateJobRequest request = new CreateJobRequest();
        request.setName("test-job");
        request.setCronExpression("0 9 * * *");
        request.setCommand("echo hello");

        Job existingJob = Job.builder().id(UUID.randomUUID()).name("test-job").build();
        when(jobRepository.findByName("test-job")).thenReturn(Optional.of(existingJob));

        assertThrows(IllegalArgumentException.class, () -> jobService.createJob(request));
    }

    @Test
    void testFindById_NotFound_ThrowsJobNotFoundException() {
        when(jobRepository.findById(testJobId)).thenReturn(Optional.empty());

        assertThrows(JobNotFoundException.class, () -> jobService.findById(testJobId));
    }

    @Test
    void testUpdateJob_CronChanged_RecomputesNextRunTime() {
        Job existingJob = Job.builder()
                .id(testJobId)
                .name("old-job")
                .cronExpression("0 9 * * *")
                .command("echo old")
                .nextRunTime(ZonedDateTime.now())
                .build();

        when(jobRepository.findById(testJobId)).thenReturn(Optional.of(existingJob));

        Job updatedJob = Job.builder()
                .id(testJobId)
                .name("new-job")
                .cronExpression("0 12 * * *")
                .command("echo new")
                .status(JobStatus.ACTIVE)
                .nextRunTime(ZonedDateTime.now().plusHours(5))
                .createdAt(ZonedDateTime.now())
                .updatedAt(ZonedDateTime.now())
                .build();

        when(jobRepository.save(any(Job.class))).thenReturn(updatedJob);

        UpdateJobRequest request = new UpdateJobRequest();
        request.setName("new-job");
        request.setCronExpression("0 12 * * *");
        request.setCommand("echo new");

        JobResponse response = jobService.updateJob(testJobId, request);

        assertNotNull(response);
        assertEquals("new-job", response.getName());
        verify(jobRepository).save(any(Job.class));
    }

    @Test
    void testDeleteJob_NotFound_ThrowsJobNotFoundException() {
        when(jobRepository.findById(testJobId)).thenReturn(Optional.empty());

        assertThrows(JobNotFoundException.class, () -> jobService.deleteJob(testJobId));
    }

    @Test
    void testDeleteJob_Success() {
        Job job = Job.builder().id(testJobId).name("test-job").build();
        when(jobRepository.findById(testJobId)).thenReturn(Optional.of(job));

        jobService.deleteJob(testJobId);

        verify(jobRepository).delete(job);
    }

    @Test
    void testActivate_Success() {
        Job job = Job.builder().id(testJobId).name("test-job").build();
        when(jobRepository.findById(testJobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenReturn(job);

        JobResponse response = jobService.activate(testJobId);

        assertNotNull(response);
        verify(jobRepository).save(any(Job.class));
    }

    @Test
    void testDeactivate_Success() {
        Job job = Job.builder().id(testJobId).name("test-job").build();
        when(jobRepository.findById(testJobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenReturn(job);

        JobResponse response = jobService.deactivate(testJobId);

        assertNotNull(response);
        verify(jobRepository).save(any(Job.class));
    }
}
