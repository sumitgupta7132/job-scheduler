# Docker Guide

Complete Docker reference for Job Scheduler.

## Architecture

### Containers
- **PostgreSQL 16** (Dockerfile.postgres)
  - Database with persistent volume
  - Health checks every 10 seconds
  
- **Spring Boot App** (Dockerfile.app)
  - Multi-stage Maven build (optimized size)
  - Runs on JRE 17 Alpine
  - Non-root user for security
  - Health checks every 30 seconds

### Network
- Bridge network: `job_scheduler_network`
- Database accessible at: `postgres:5432` (internal)
- Application exposed at: `localhost:8080` (external)

### Storage
- PostgreSQL data: `postgres_data` volume (persistent)
- Survives `docker-compose down` but NOT `docker-compose down -v`

## Getting Started

### Start Services
```bash
docker-compose up -d
```

First time takes 60-120 seconds (Maven build + migrations).
Subsequent launches: 30-45 seconds (images cached).

### Stop Services
```bash
docker-compose down      # Keep volumes
docker-compose down -v   # Remove everything (reset)
```

### View Status
```bash
docker-compose ps

# Expected output:
# NAME            STATUS
# job_scheduler_db   Up (healthy)
# job_scheduler_app  Up (healthy)
```

## Monitoring

### Follow Logs
```bash
docker-compose logs -f app              # App logs (real-time)
docker-compose logs -f postgres         # Database logs
docker-compose logs --tail=50 app       # Last 50 lines
docker-compose logs -f                  # All services
```

### Expected Startup Sequence (first run)
```
0-10s:   postgres: "database system is ready to accept connections"
10-20s:  app: "Starting JobSchedulerApplication"
20-40s:  app: "Executing Flyway migrations..."
40-50s:  app: "Successfully validated migration V1"
50-60s:  app: "Successfully validated migration V2"
60-70s:  app: "Started JobSchedulerApplication in X.XXX seconds"
```

### Check Container Details
```bash
docker-compose exec app env                # View app environment
docker-compose exec postgres psql -U scheduler_user -d job_scheduler -c "\dt"  # List tables
```

## Database Access

### Connect to PostgreSQL
```bash
docker-compose exec postgres psql -U scheduler_user -d job_scheduler
```

### Inside psql
```sql
\dt                                    -- List all tables
SELECT * FROM flyway_schema_history;   -- View migrations
SELECT * FROM jobs;                    -- View all jobs
SELECT * FROM job_executions;          -- View executions
SELECT COUNT(*) FROM job_execution_logs;  -- Count logs
\q                                     -- Exit
```

### Query Examples
```sql
-- Find failed jobs
SELECT id, status, error_message, finished_at 
FROM job_executions 
WHERE status = 'FAILED' 
ORDER BY finished_at DESC 
LIMIT 10;

-- Get job execution logs
SELECT log_level, log_message, timestamp 
FROM job_execution_logs 
WHERE job_execution_id = 'YOUR_JOB_ID_HERE'
ORDER BY timestamp DESC;

-- Check distributed locks
SELECT job_id, instance_id, acquired_at, expires_at 
FROM job_locks;
```

## Troubleshooting

### Connection Refused Error
**Symptom**: `java.sql.SQLException: Connection refused`

**Cause**: PostgreSQL not ready yet (takes 10-30 seconds on first launch)

**Solution**:
```bash
# Wait and check
docker-compose logs postgres | grep "ready"

# Or just wait 60 seconds and try again
docker-compose restart app
```

### Port Already in Use
**Symptom**: `bind: address already in use`

**Solution - Option 1 (Kill existing process)**:
```bash
kill $(lsof -t -i :8080)    # Kill port 8080
kill $(lsof -t -i :5432)    # Kill port 5432
docker-compose up -d
```

**Solution - Option 2 (Change ports)**:
Edit `docker-compose.yml`:
```yaml
app:
  ports:
    - "8081:8080"    # Use 8081 instead

postgres:
  ports:
    - "5433:5432"    # Use 5433 instead
```

Then restart:
```bash
docker-compose up -d
```

### App Container Unhealthy
**Symptom**: `docker-compose ps` shows app as "unhealthy"

**Debug**:
```bash
# View full logs
docker-compose logs app

# Look for errors like:
# - "Connection refused" → DB not ready, wait 30-60s
# - "Schema validation" → Migration didn't run
# - Other exceptions → Check database and logs
```

**Solution - Full Reset**:
```bash
docker-compose down -v              # Remove all containers/volumes
docker system prune -f              # Clean up unused images
docker-compose up -d                # Fresh start
```

### Schema Validation Error
**Symptom**: `Schema-validation: missing column [finished_at]`

**Cause**: Database migrations didn't run

**Debug**:
```bash
docker-compose exec postgres psql -U scheduler_user -d job_scheduler \
  -c "SELECT * FROM flyway_schema_history;"
```

**Solution**:
```bash
# If migrations are missing, reset:
docker-compose down -v
docker-compose up -d
```

### Can't Connect to Database from Outside Docker
**Issue**: `psql: could not translate host name "postgres" to address`

**Reason**: `postgres` hostname only works inside Docker network

**Solution**: Use `localhost` instead:
```bash
psql -h localhost -U scheduler_user -d job_scheduler
```

## Performance

### Startup Times
```
First launch:       60-120 seconds
- Maven build:      30-45 seconds
- Docker build:     10-20 seconds
- App initialization: 15-30 seconds
- Migrations:       5-10 seconds

Subsequent:         30-45 seconds (images cached)
```

### Database Performance
- Connection pool: min 2, max 10 (dev), configurable
- Batch operations: 20 per batch
- Indexes on: job_id, status, timestamps
- Query time: <10ms (typical)

### Resource Usage (typical)
- PostgreSQL container: 50-100 MB RAM
- App container: 200-400 MB RAM
- Disk (images): 500 MB (cached)

## Building Images Manually

### Build Only
```bash
docker-compose build                    # Build all images
docker-compose build --no-cache         # Rebuild from scratch
docker-compose build app               # Build app only
docker-compose build postgres          # Build postgres only
```

### Build and Tag
```bash
docker build -f Dockerfile.postgres -t job-scheduler-db:latest .
docker build -f Dockerfile.app -t job-scheduler-app:latest .
```

### Push to Registry
```bash
docker tag job-scheduler-app:latest myregistry.com/job-scheduler-app:latest
docker push myregistry.com/job-scheduler-app:latest
```

## Environment Variables

### App Configuration
```yaml
SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/job_scheduler
SPRING_DATASOURCE_USERNAME: scheduler_user
SPRING_DATASOURCE_PASSWORD: scheduler_password
SPRING_FLYWAY_ENABLED: "true"
SPRING_JPA_HIBERNATE_DDL_AUTO: validate
```

### Database Configuration
```yaml
POSTGRES_DB: job_scheduler
POSTGRES_USER: scheduler_user
POSTGRES_PASSWORD: scheduler_password
```

### Override Variables
Create `.env` file:
```
POSTGRES_PASSWORD=your_password
POSTGRES_USER=your_user
```

Then docker-compose automatically loads it.

## Scaling to Multiple Instances

### Docker Compose with Multiple Replicas
```yaml
version: '3.8'
services:
  postgres:
    # ... existing config ...

  app:
    build:
      context: .
      dockerfile: Dockerfile.app
    environment:
      INSTANCE_ID: "app-1"
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/job_scheduler
    deploy:
      replicas: 3    # Run 3 instances
    depends_on:
      postgres:
        condition: service_healthy
    ports:
      - "8080-8082:8080"    # Port range
```

Each instance:
- Gets unique INSTANCE_ID
- Coordinates via database locks
- Registers itself in the system

### Load Balancing with Nginx
```yaml
  nginx:
    image: nginx:alpine
    ports:
      - "80:80"
    volumes:
      - ./nginx.conf:/etc/nginx/nginx.conf:ro
    depends_on:
      - app
```

nginx.conf:
```nginx
upstream app {
    server app:8080;
}

server {
    listen 80;
    location / {
        proxy_pass http://app;
    }
}
```

## Production Checklist

- [ ] Use separate networks for database and app
- [ ] Use secrets management (not env vars for passwords)
- [ ] Add resource limits (memory, CPU)
- [ ] Enable logging drivers (ELK, CloudWatch, etc.)
- [ ] Set up monitoring (Prometheus, Grafana)
- [ ] Configure backups for postgres_data volume
- [ ] Use health checks with appropriate timeouts
- [ ] Set restart policies
- [ ] Enable log rotation
- [ ] Use specific image tags (not latest)
- [ ] Test failover scenarios
- [ ] Document environment-specific configs

## Cleanup

### Remove Stopped Containers
```bash
docker-compose rm
```

### Remove Unused Images
```bash
docker image prune -f
```

### Remove Unused Volumes
```bash
docker volume prune -f
```

### Complete Cleanup
```bash
docker-compose down -v
docker system prune -f
```

## Files Overview

- **Dockerfile.postgres** - PostgreSQL 16 Alpine configuration
- **Dockerfile.app** - Multi-stage Spring Boot build
- **docker-compose.yml** - Orchestration and networking
- **.dockerignore** - Files excluded from build context
- **.env.example** - Environment variable template

## Health Checks

### PostgreSQL
- Endpoint: `pg_isready -U scheduler_user -d job_scheduler`
- Interval: 10 seconds
- Timeout: 5 seconds
- Retries: 5
- Start period: 5 seconds

### Spring Boot App
- Endpoint: `http://localhost:8080/actuator/health`
- Interval: 30 seconds
- Timeout: 10 seconds
- Retries: 5
- Start period: 60 seconds (app startup time)

## Common Commands Quick Reference

```bash
# Start/Stop
docker-compose up -d              # Start in background
docker-compose down               # Stop and remove containers
docker-compose down -v            # Also remove volumes

# Monitoring
docker-compose ps                 # Status
docker-compose logs -f            # Follow logs
docker-compose logs app           # App logs only
docker-compose logs postgres      # DB logs only

# Restart
docker-compose restart            # Restart all services
docker-compose restart app        # Restart app only

# Database
docker-compose exec postgres psql -U scheduler_user -d job_scheduler

# Rebuild
docker-compose build --no-cache   # Rebuild images
docker-compose pull               # Pull latest base images
```

## Performance Tuning

### PostgreSQL Connection Pool
Edit `docker-compose.yml`:
```yaml
environment:
  SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE: "20"
  SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE: "5"
```

### JVM Memory for App
```yaml
environment:
  JAVA_OPTS: "-Xmx512m -Xms256m"
```

### Database Batch Size
```yaml
environment:
  SPRING_JPA_PROPERTIES_HIBERNATE_JDBC_BATCH_SIZE: "50"
```

---

**Last Updated**: 2026-06-21
