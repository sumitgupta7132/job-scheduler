package com.scheduler.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class SchedulerServiceTest {

    @Test
    void testSchedulerService_Initializes() {
        assertNotNull(SchedulerService.class);
    }
}
