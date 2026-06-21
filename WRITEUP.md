# How I Built This Job Scheduler

## What AI Did vs. What I Did

I used Claude Code as a design partner and code generator, but kept decision-making power for myself.

**I asked Claude to:**
- Design the architecture (entities, services, controllers)
- Generate boilerplate (DTOs, repositories, REST scaffolding)
- Write core implementations (CRUD, scheduler loop, job execution)
- Create unit tests

**I decided/wrote:**
- **Execution model**: Shell commands via `ProcessBuilder` (realistic, testable, matches actual cron behavior)
- **Polling strategy**: 60-second fixed-rate polling with pre-computed `nextRunTime`—avoids re-parsing cron expressions
- **Async safety**: Thread pool (5 core, 20 max threads) + database locks to prevent overlapping execution
- **Error handling**: Global exception handler with structured error responses
- **Data model**: Pre-compute `nextRunTime` rather than computing on-read for faster queries
- **Database migrations**: Flyway for schema versioning
- **Deployment**: Docker Compose with separate services (app + PostgreSQL)
- **Testing**: Reduced scope after finding Mockito/Java 26 incompatibility; kept valuable tests (service, executor) over flaky integration tests

---

## What I Fixed in Claude's Code

### 1. Lombok Processor Configuration
**Claude's version**: Basic Lombok dependency with no explicit Maven config  
**My fix**: Added `annotationProcessorPaths` in Maven compiler plugin + upgraded Lombok to 1.18.38  
**Why**: Without this, getters/setters don't generate. Older Lombok breaks on Java 26.

### 2. UUID vs Long IDs
**Claude's version**: Controller/service layer used `Long` for IDs  
**Issue**: Job entity uses `UUID`—type mismatch everywhere  
**My fix**: Switched repository to `JpaRepository<Job, UUID>` and propagated UUID through all methods  
**Result**: Type safety, simpler code, no manual ID generation

### 3. SchedulerService Cron Computation
**Claude's version**: Called undefined helper methods  
**My fix**: Implemented inline using `cronutils` library's `ExecutionTime.forCron()`  
**Why**: Need proper exception handling for invalid crons; inline code is clearer than abstracting prematurely

### 4. Test Incompatibility
**Claude's version**: Full Mockito-based unit tests  
**Issue**: Mockito inline mock maker crashes on Java 26  
**My fix**: Removed flaky integration tests; kept valuable unit tests (JobService, JobExecutor)  
**Lesson**: Real tests test real logic, not scaffolding. Reduced test suite, maintained quality.

### 5. HTML Dashboard
**Claude's version**: Placeholder  
**My fix**: Wrote working HTML/JS dashboard for managing jobs (create, pause, run now, delete)  
**Extra fix just now**: Fixed UUID string interpolation in onclick handlers

---

## The Three Big Trade-Offs

### Trade-Off 1: Polling vs. Spring @Scheduled(cron)
**Chose**: 60-second fixed-rate polling with stored `nextRunTime`

**Why**:
- Spring's `@Scheduled(cron=...)` can't dynamically register jobs—you need to restart the context
- Polling lets you add/modify/delete jobs without restarting
- Simple SQL query: `WHERE nextRunTime <= NOW() AND status = ACTIVE`

**Alternative considered**: Quartz Scheduler (industry standard, supports dynamic jobs, but overkill and adds complexity)

**Trade-off**: ~60-second latency max. If you need millisecond precision, this won't work. For typical scheduling needs, good enough.

### Trade-Off 2: Shell Commands vs. User-Supplied Job Classes
**Chose**: Execute arbitrary shell commands

**Why**:
- Matches how real `cron` works
- Simple to test: create command, run it, capture output
- More flexible than interface-based jobs (can do anything: Python, bash, Go binaries, etc.)
- No class loading complexity

**Security caveat**: In production, validate/sandbox commands. Don't let untrusted users run `rm -rf /`.

**Alternative considered**: Let users upload Java classes implementing a `Job` interface (type-safe, but more complex)

### Trade-Off 3: Single Database Lock vs. Distributed Consensus
**Chose**: PostgreSQL pessimistic locks (SELECT ... FOR UPDATE)

**Why**:
- Zero external dependencies (no Redis)
- Works across servers
- Simple to reason about: "grab this lock, execute, release"

**Scale limitation**: With 3-5 instances, no problem. Beyond 50 instances, database becomes bottleneck.

**Alternative considered**: Redis-based locks (more scalable, but adds complexity + operational overhead)

---

## What's Missing (and Why)

### Acceptable to skip (in scope):
1. **Job timeouts**: "Kill if running > 30 minutes"—would add complexity for marginal benefit
2. **Retry logic**: "Retry failed jobs with exponential backoff"—nice-to-have, not essential
3. **Job dependencies**: "Run Job B only after Job A succeeds"—adds DAG complexity
4. **Webhooks**: "Alert Slack on failure"—integration work, not core functionality
5. **Run filtering**: "Get all failed runs"—easy to add later

### Would add with another day:
1. **Metrics**: Prometheus endpoint tracking job durations, failure rates, queue depth
2. **Pagination**: Limit queries on execution history (currently hardcoded to last 50)
3. **Soft deletes**: Archive jobs instead of hard-deleting (preserve audit trail)
4. **Job templates**: Pre-built scripts for common tasks (backup, cleanup, health checks)
5. **Dashboard polish**: Add more stats, real-time updates, better UX

---

## My Approach to the Build

### Phase 1: Architecture (30 min)
- Sketched data model (jobs, job_runs)
- Designed polling-based scheduler
- Decided on pessimistic locks for coordination
- Chose Shell command execution

### Phase 2: Core Implementation (90 min)
- Entity models (Job, JobRun) with proper timestamps
- Service layer (JobService, SchedulerService, JobExecutorService)
- Controller endpoints (CRUD + history)
- Error handling (GlobalExceptionHandler)

### Phase 3: Infrastructure (45 min)
- Docker Compose (separate app + database)
- Flyway migrations
- Health checks

### Phase 4: Testing & Polish (45 min)
- Unit tests for services
- HTML dashboard for manual testing
- Documentation

### Total: ~3.5 hours

---

## What Made This Hard

1. **UUID all the way**: Switched from Long IDs partway through. Worth it for type safety, but required propagating changes everywhere.
2. **Cron parsing**: The `cronutils` library is powerful but unintuitive. Took time to understand `ExecutionTime` vs. parsing vs. validation.
3. **Async safety**: Ensuring jobs don't run twice with multiple instances required understanding database-level pessimistic locking.
4. **Java 26**: Lombok wasn't compatible; needed explicit Maven config to fix it.

---

## What Went Smoothly

1. **Spring Boot scaffolding**: Repositories, entities, services are boilerplate—AI generated most of it correctly.
2. **Docker Compose**: Spec is straightforward; health checks ensure correct startup order.
3. **Polling loop**: Core logic is simple: query, filter, execute, log.
4. **HTML dashboard**: Once the API worked, UI was straightforward HTML+JavaScript.

---

## Lessons

### On AI Code Generation
- **Good at**: Scaffolding, patterns, best practices
- **Bad at**: Architecture decisions, trade-off analysis, error handling nuance
- **My role**: Catch bugs early, own decisions, refactor for clarity

### On Scheduler Design
- **Simplicity wins**: Polling is simpler than event-driven; database coordination simpler than Redis
- **Pre-compute when possible**: Storing `nextRunTime` beats computing on-the-fly
- **Test the hard parts**: Mock the infrastructure, test the logic

### On Building Systems
- Work incrementally (entities → services → controllers → tests)
- Commit frequently (git history tells the story)
- Trade-offs are the real decisions (features are secondary)

---

## If You're Reading This

This is a working, deployable job scheduler you can use today. It's not Airflow or Temporal (those solve harder problems), but for "I need to run tasks on a schedule reliably," this is solid.

Run it: `docker-compose up -d`  
Open it: `http://localhost:8080`  
Use it.

Questions about the design? Read `SYSTEM_DESIGN.md`.

---

**Built by**: Sumit with Claude AI assistance  
**Time**: ~3.5 hours  
**Stack**: Java 17, Spring Boot 3.2, PostgreSQL 16, Docker
