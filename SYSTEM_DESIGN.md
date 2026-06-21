# System Design

## The Big Picture

We have a scheduler that sits on top of a database. Every 10 seconds, it wakes up and asks: "Are there any jobs due to run?" If yes, it runs them in parallel. Multiple instances can run at the same time—the database makes sure each job only executes once.

```
Instance 1, 2, 3... all running    →    PostgreSQL Database    ←    All store results here
           ↓                                       ↓
        Poll jobs                          Coordinate via locks
        ↓
    Run what's due
    (but not if another
    instance is running it)
```

---

## Architecture

### The Layers

**Controllers** (REST API)
- JobController: Create, read, update, delete jobs; pause/resume them
- JobRunController: View execution history

**Services** (Business Logic)
- JobService: Manage job definitions (CRUD + validation)
- SchedulerService: Poll for due jobs, compute next run time, submit to executor
- JobExecutorService: Actually execute jobs, capture output, log results

**Database**
- PostgreSQL: Persistent storage for job definitions and execution history

### The Flow

1. **Startup**: Load all jobs from database
2. **Every 10 seconds**: Query for jobs where `nextRunTime <= NOW()`
3. **For each due job**:
   - Lock it (so only one instance runs it)
   - Compute the next run time using the cron expression
   - Submit to thread pool for async execution
4. **Async Execution**:
   - Run the shell command
   - Capture output and exit code
   - Record success/failure in database
5. **Release lock**: Other instances can now execute this job again next cycle

---

## Data Model

### `jobs` table
Stores job definitions:
```
id              UUID (primary key)
name            VARCHAR (unique)
description     TEXT
cron_expression VARCHAR (e.g., "0 9 * * 1-5" = weekdays at 9 AM)
command         TEXT (shell command to run)
status          VARCHAR (ACTIVE or INACTIVE)
next_run_time   TIMESTAMP (when this job should run next)
last_run_time   TIMESTAMP (when it last ran)
created_at      TIMESTAMP
updated_at      TIMESTAMP
```

### `job_runs` table
Stores execution history (one row per run):
```
id              UUID (primary key)
job_id          UUID (foreign key to jobs)
status          VARCHAR (SUCCESS, FAILED, RUNNING)
scheduled_time  TIMESTAMP (when it was supposed to run)
started_at      TIMESTAMP (when it actually started)
finished_at     TIMESTAMP (when it finished)
duration_ms     BIGINT (how long it took)
error_message   TEXT (if it failed, why)
exit_code       INT (process exit status)
created_at      TIMESTAMP
```

---

## Key Components

### SchedulerService
The heart of the system. Every 10 seconds it:
1. Queries: "Give me all ACTIVE jobs where `nextRunTime <= NOW()`"
2. For each job found:
   - Acquires a database lock (pessimistic write lock)
   - Computes next run time using the cron expression
   - Submits to thread pool
   - Releases lock

**Why the lock?** If 3 instances all find the same job due at 2:00 PM, we need only 1 to run it. The lock ensures that.

### JobExecutorService
Runs a single job. Does:
1. Create a `JobRun` record with status=RUNNING
2. Execute the shell command using `ProcessBuilder`
3. Capture stdout/stderr
4. On success: update `JobRun` with status=SUCCESS, save duration
5. On failure: update with status=FAILED, save error message
6. Update the job's `last_run_time`

### JobService
Standard CRUD for job definitions. Also validates cron expressions—if you try to create a job with `"0 25 * * *"` (hour 25 doesn't exist), it rejects it.

---

## Why We Made These Choices

### 1. Polling vs. Event-Driven
**We chose**: Polling every 10 seconds  
**Why**: Simpler. You don't need Redis or message queues. Database queries are predictable.  
**Trade-off**: Max 10-second latency. If you need millisecond precision, this isn't right.

### 2. Pre-Computed Next Run Time
**We chose**: Store `nextRunTime` in the database  
**Why**: Avoids re-parsing the cron expression every 10 seconds. Query is simple: `WHERE nextRunTime <= NOW()`  
**Alternative**: Compute on-the-fly = slower queries on large job counts.

### 3. Database Locks for Coordination
**We chose**: PostgreSQL pessimistic locks (`SELECT ... FOR UPDATE`)  
**Why**: Simple, no external dependency (Redis). Works across servers.  
**Trade-off**: Database becomes a bottleneck if you have 100+ instances. For 3-5 instances, no problem.

### 4. Shell Command Execution
**We chose**: Execute arbitrary shell commands  
**Why**: Matches how `cron` works. Realistic. Can run scripts, binaries, anything.  
**Security caveat**: Validate/sanitize commands in production. Don't let users run `rm -rf /`.

### 5. Thread Pool (5 core, 20 max)
**We chose**: Async execution in a thread pool  
**Why**: Scheduler doesn't block while jobs run. Can handle bursts without slowing down polling.

---

## Scaling Across Multiple Instances

### Single Instance
Works perfectly. Scheduler polls, jobs run, all is logged.

### Two or More Instances
- All instances are connected to the same database
- All poll every 10 seconds
- Database locks prevent duplicate execution
- If instance 1 crashes, instance 2 picks up the job next cycle

**Example**: 3 instances, 300 jobs
- Each instance can handle ~100 concurrent jobs
- 3 × 100 = 300 concurrent
- Scales roughly linearly (up to ~10 instances)

### Going Higher (100+ instances)
- Database polling becomes bottleneck
- Consider: Redis-based locks, or event-driven with message queues
- Or: Partition jobs across instances (instance 1 handles job IDs 1-1000, instance 2 handles 1001-2000, etc.)

---

## Execution Guarantees

### "At-Least-Once" Semantics
Each job runs at least once. If a job crashes mid-execution, it's marked FAILED but still considered "run." Next cycle, it runs again (if scheduled).

### No Duplicates (with database locks)
A job will NOT run twice for the same scheduled time, even with multiple instances. The lock ensures it.

### But...
- If you kill a long-running job and 2 instances both try to execute it, both might start before either completes. Plan accordingly.
- We don't have "job deduplication" based on execution ID; we assume jobs are idempotent or handle retries themselves.

---

## Monitoring

### Useful Queries
```sql
-- All jobs
SELECT * FROM jobs ORDER BY created_at DESC;

-- Failed executions in last 24 hours
SELECT * FROM job_runs 
WHERE status = 'FAILED' 
  AND started_at > NOW() - INTERVAL '24 hours'
ORDER BY started_at DESC;

-- Average job duration (slowest 10)
SELECT j.name, AVG(jr.duration_ms) as avg_ms
FROM jobs j
JOIN job_runs jr ON j.id = jr.job_id
GROUP BY j.name
ORDER BY avg_ms DESC
LIMIT 10;

-- Jobs that haven't run in a week
SELECT * FROM jobs 
WHERE last_run_time IS NULL 
   OR last_run_time < NOW() - INTERVAL '7 days';
```

### Logs to Watch For
- `SchedulerService`: DEBUG logs show polling cycles, jobs found/submitted
- `JobExecutorService`: INFO logs show execution outcomes
- `GlobalExceptionHandler`: ERROR logs for any crashes

---

## Limitations & Future Improvements

### Current Limitations
1. **No job dependencies**: Can't say "run Job B after Job A succeeds"
2. **No retry logic**: Failed jobs don't automatically retry
3. **No timeout enforcement**: Long-running jobs never timeout
4. **No horizontal sharding**: Polling scales linearly with instance count
5. **No webhooks/alerts**: No way to notify you when a job fails

### Easy Wins (if you have time)
1. Add retry logic with exponential backoff
2. Add `timeout_seconds` field to jobs
3. Add Prometheus metrics (job_execution_duration, job_failure_count, etc.)
4. Add run filtering: `GET /api/runs?status=FAILED` (currently all or one job)

### Medium Effort
1. Redis-based locks for 100+ instance deployments
2. Web dashboard (HTML + JS, already started)
3. Job templates for common tasks

### Hard
1. Job DAGs (A → B → C pipelines)
2. Distributed tracing (OpenTelemetry)
3. Multi-region deployments with conflict resolution

---

## Testing Strategy

### Unit Tests
- **JobService**: Cron validation, CRUD operations
- **JobExecutorService**: Command execution, output capture, error handling

### What We Skip
- Full integration tests with database (fragile, slow, environment-dependent)
- UI tests (manual testing works fine)

### How to Test Locally
1. Create a test job: `curl -X POST ... "sleep 2; echo done"`
2. Wait for it to run (up to 10 seconds)
3. Check execution history: `curl http://localhost:8080/api/runs`

---

## Tech Stack

| Part | Tech | Version |
|------|------|---------|
| Framework | Spring Boot | 3.2.0 |
| Language | Java | 17 |
| Database | PostgreSQL | 16 |
| ORM | Hibernate/JPA | 6.x |
| Job Execution | ProcessBuilder | Built-in Java |
| Cron Parsing | cronutils | 9.2.1 |
| Connection Pool | HikariCP | 5.x |
| Migrations | Flyway | Latest |
| Build | Maven | 3.x |

---

## Summary

- **Simple**: Polls database for due jobs, runs them, records results
- **Distributed**: Works across multiple instances without external dependencies
- **Reliable**: Database coordination ensures no duplicates
- **Observable**: Full execution history logged
- **Scalable**: Linearly up to ~10 instances; higher requires architectural changes

The design prioritizes simplicity and reliability over features. If you need advanced scheduling, consider Apache Airflow or Temporal.
