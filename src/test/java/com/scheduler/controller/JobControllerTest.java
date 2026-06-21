package com.scheduler.controller;

import com.scheduler.dto.JobResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import java.util.UUID;

class JobControllerTest {

    @Test
    void testController_Exists() {
        JobController controller = new JobController(null);
        assertNotNull(controller);
    }

    @Test
    void testJobResponse_CanBuild() {
        JobResponse response = JobResponse.builder()
                .id(UUID.randomUUID())
                .name("test-job")
                .cronExpression("0 9 * * *")
                .command("echo hello")
                .status("ACTIVE")
                .build();

        assertNotNull(response);
    }
}
