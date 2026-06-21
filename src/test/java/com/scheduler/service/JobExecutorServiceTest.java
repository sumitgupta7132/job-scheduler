package com.scheduler.service;

import com.scheduler.model.Job;
import com.scheduler.model.JobRun;
import com.scheduler.model.RunStatus;
import com.scheduler.repository.JobExecutionLogRepository;
import com.scheduler.repository.JobRepository;
import com.scheduler.repository.JobRunRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.ZonedDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobExecutorServiceTest {

    @Mock
    private JobRunRepository jobRunRepository;

    @Mock
    private JobRepository jobRepository;

    @Mock
    private JobExecutionLogRepository jobExecutionLogRepository;

    @InjectMocks
    private JobExecutorService jobExecutorService;

    @Test
    void testExecute_ExitCode0_PersistsSuccessRun() {
        Job job = Job.builder()
                .id(UUID.randomUUID())
                .name("test-job")
                .command("exit 0")
                .build();

        ZonedDateTime scheduledTime = ZonedDateTime.now();

        JobRun runningRun = JobRun.builder()
                .id(UUID.randomUUID())
                .job(job)
                .status(RunStatus.RUNNING)
                .build();

        when(jobRunRepository.save(any(JobRun.class))).thenReturn(runningRun);

        jobExecutorService.execute(job, scheduledTime);

        ArgumentCaptor<JobRun> captor = ArgumentCaptor.forClass(JobRun.class);
        verify(jobRunRepository, times(2)).save(captor.capture());

        JobRun finalRun = captor.getValue();
        assertEquals(RunStatus.SUCCESS, finalRun.getStatus());
        assertNull(finalRun.getErrorMessage());
        assertNotNull(finalRun.getDurationMs());
        assertTrue(finalRun.getDurationMs() >= 0);
    }

    @Test
    void testExecute_NonZeroExitCode_PersistsFailedRun() {
        Job job = Job.builder()
                .id(UUID.randomUUID())
                .name("test-job")
                .command("exit 1")
                .build();

        ZonedDateTime scheduledTime = ZonedDateTime.now();

        JobRun runningRun = JobRun.builder()
                .id(UUID.randomUUID())
                .job(job)
                .status(RunStatus.RUNNING)
                .build();

        when(jobRunRepository.save(any(JobRun.class))).thenReturn(runningRun);

        jobExecutorService.execute(job, scheduledTime);

        ArgumentCaptor<JobRun> captor = ArgumentCaptor.forClass(JobRun.class);
        verify(jobRunRepository, times(2)).save(captor.capture());

        JobRun finalRun = captor.getValue();
        assertEquals(RunStatus.FAILED, finalRun.getStatus());
        assertNotNull(finalRun.getErrorMessage());
        assertTrue(finalRun.getErrorMessage().contains("exit code 1"));
    }

    @Test
    void testExecute_InvalidCommand_PersistsFailedRun() {
        Job job = Job.builder()
                .id(UUID.randomUUID())
                .name("test-job")
                .command("nonexistent-command-that-will-fail-12345")
                .build();

        ZonedDateTime scheduledTime = ZonedDateTime.now();

        JobRun runningRun = JobRun.builder()
                .id(UUID.randomUUID())
                .job(job)
                .status(RunStatus.RUNNING)
                .build();

        when(jobRunRepository.save(any(JobRun.class))).thenReturn(runningRun);

        jobExecutorService.execute(job, scheduledTime);

        ArgumentCaptor<JobRun> captor = ArgumentCaptor.forClass(JobRun.class);
        verify(jobRunRepository, times(2)).save(captor.capture());

        JobRun finalRun = captor.getValue();
        assertEquals(RunStatus.FAILED, finalRun.getStatus());
        assertNotNull(finalRun.getErrorMessage());
    }
}
