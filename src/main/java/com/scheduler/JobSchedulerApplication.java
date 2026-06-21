package com.scheduler;

import com.scheduler.service.JobService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class JobSchedulerApplication {

    public static void main(String[] args) {
        ApplicationContext context = SpringApplication.run(JobSchedulerApplication.class, args);
        context.getBean(JobService.class).init();
    }

}
