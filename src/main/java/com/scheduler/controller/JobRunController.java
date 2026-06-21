package com.scheduler.controller;

import com.scheduler.dto.JobRunResponse;
import com.scheduler.repository.JobRunRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class JobRunController {
    private final JobRunRepository jobRunRepository;

    @GetMapping("/jobs/{jobId}/runs")
    public ResponseEntity<List<JobRunResponse>> getJobRuns(
            @PathVariable UUID jobId,
            @RequestParam(defaultValue = "10") int limit) {
        limit = Math.min(limit, 100);
        Pageable pageable = PageRequest.of(0, limit);
        List<JobRunResponse> runs = jobRunRepository.findByJobIdOrderByScheduledTimeDesc(jobId, pageable)
                .stream()
                .map(JobRunResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(runs);
    }

    @GetMapping("/runs")
    public ResponseEntity<List<JobRunResponse>> getRecentRuns(
            @RequestParam(defaultValue = "10") int limit) {
        limit = Math.min(limit, 100);
        Pageable pageable = PageRequest.of(0, limit);
        List<JobRunResponse> runs = jobRunRepository.findAllByOrderByScheduledTimeDesc(pageable)
                .stream()
                .map(JobRunResponse::from)
                .collect(Collectors.toList());
        return ResponseEntity.ok(runs);
    }
}
