# Job Scheduler

A simple, reliable way to run your tasks on a schedule. Think of it like `cron`, but as a REST API you can manage from anywhere.

## What is it?

This is a distributed job scheduler service built with Spring Boot and PostgreSQL. You can:
- Create jobs that run on a schedule (e.g., "every day at 2 AM")
- Run shell commands, scripts, or anything your system can execute
- See the execution history and logs for every run
- Scale it across multiple servers—jobs only run once, even if you have 10 instances

## Quick Start (2 minutes)

### What You Need
- Docker & Docker Compose (or Java 17 + PostgreSQL 16)

### Start It
```bash
docker-compose up -d
```

Wait ~10 seconds for PostgreSQL and the app to be ready.

### DashBoard
```dtd
curl http://localhost:8080/dashboard.html
```
Use Dashboard to Create and Manage Jobs

### Test It
```bash
# Check health
curl http://localhost:8080/actuator/health

# Create your first job (runs every minute)
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "hello-world",
    "cronExpression": "*/1 * * * *",
    "command": "echo Hello from Job Scheduler"
  }'

# List all jobs
curl http://localhost:8080/api/jobs

# Open the dashboard
open http://localhost:8080
```

That's it! Your job is now running every minute.

---

## Common Examples

### Daily backup at 2 AM
```bash
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "nightly-backup",
    "description": "Backup database",
    "cronExpression": "0 2 * * *",
    "command": "pg_dump mydb | gzip > /backups/db_$(date +%Y%m%d).sql.gz"
  }'
```

### Every 5 minutes (health check)
```bash
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "health-check",
    "cronExpression": "*/5 * * * *",
    "command": "curl -s http://example.com/health || echo down"
  }'
```

### Weekdays at 9 AM (report generation)
```bash
curl -X POST http://localhost:8080/api/jobs \
  -H "Content-Type: application/json" \
  -d '{
    "name": "weekly-report",
    "cronExpression": "0 9 * * 1-5",
    "command": "python /scripts/generate_report.py"
  }'
```

### Pause/resume a job
```bash
# Pause
curl -X PATCH http://localhost:8080/api/jobs/{job-id}/deactivate

# Resume
curl -X PATCH http://localhost:8080/api/jobs/{job-id}/activate
```

---

## Cron Format (Super Quick Guide)

Standard UNIX cron: `minute hour day month weekday`

```
┌──────── minute (0-59)
│ ┌────── hour (0-23)
│ │ ┌──── day of month (1-31)
│ │ │ ┌── month (1-12)
│ │ │ │ ┌─ day of week (0-6, 0=Sunday)
│ │ │ │ │
* * * * *
```

| Example | Meaning |
|---------|---------|
| `0 0 * * *` | Every day at midnight |
| `0 */4 * * *` | Every 4 hours |
| `*/15 * * * *` | Every 15 minutes |
| `0 9 * * 1-5` | 9 AM on weekdays |
| `0 0 1 * *` | First day of month |

Learn more: https://crontab.guru/

---

## API Endpoints

### Managing Jobs
| Method | Path | What it does |
|--------|------|-------------|
| `GET` | `/api/jobs` | List all jobs |
| `POST` | `/api/jobs` | Create a new job |
| `GET` | `/api/jobs/{id}` | Get one job |
| `PUT` | `/api/jobs/{id}` | Update a job |
| `PATCH` | `/api/jobs/{id}/activate` | Resume a job |
| `PATCH` | `/api/jobs/{id}/deactivate` | Pause a job |
| `POST` | `/api/jobs/{id}/trigger` | Run it now (don't wait for schedule) |
| `DELETE` | `/api/jobs/{id}` | Delete a job |

### Viewing Results
| Method | Path | What it does |
|--------|------|-------------|
| `GET` | `/api/runs?limit=50` | Recent executions (all jobs) |
| `GET` | `/api/jobs/{id}/runs?limit=50` | Executions for one job |

### Health
| Method | Path | What it does |
|--------|------|-------------|
| `GET` | `/actuator/health` | Is the service up? |

---

## Manual Setup (if you don't want Docker)

### Prerequisites
- Java 17+
- PostgreSQL 16+
- Maven 3.8+

### Steps
```bash
# 1. Start PostgreSQL
brew services start postgresql@16  # macOS
# or
sudo systemctl start postgresql    # Linux

# 2. Create database
psql -U postgres -c "CREATE USER scheduler_user WITH PASSWORD 'scheduler_password';"
psql -U postgres -c "CREATE DATABASE job_scheduler OWNER scheduler_user;"

# 3. Build
mvn clean package

# 4. Run
java -jar target/job-scheduler-1.0.0.jar
```

API at `http://localhost:8080`

---

## Scaling to Multiple Instances

Want to handle more jobs? Run multiple instances—they coordinate via the database so jobs never run twice.

```bash
# Start all three at once
docker-compose up -d --scale app=3
```

Or manually:
```bash
# First instance (already running)
docker-compose up -d

# Second instance on port 8081
docker run -d \
  --name job_scheduler_app_2 \
  --network job_scheduler_network \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/job_scheduler \
  -e SPRING_DATASOURCE_USERNAME=scheduler_user \
  -e SPRING_DATASOURCE_PASSWORD=scheduler_password \
  -p 8081:8080 \
  job-scheduler-app

# Third instance on port 8082
docker run -d \
  --name job_scheduler_app_3 \
  --network job_scheduler_network \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/job_scheduler \
  -e SPRING_DATASOURCE_USERNAME=scheduler_user \
  -e SPRING_DATASOURCE_PASSWORD=scheduler_password \
  -p 8082:8080 \
  job-scheduler-app
```

All 3 instances share one database, coordinate via locks, and jobs run on schedule—never duplicated.

---

## Monitoring

### View Logs
```bash
# Follow logs
docker-compose logs -f app

# Database logs
docker-compose logs -f postgres
```

### Check Database
```bash
# Connect to database
docker-compose exec postgres psql -U scheduler_user -d job_scheduler

# Inside psql:
SELECT * FROM jobs;
SELECT * FROM job_runs ORDER BY started_at DESC LIMIT 10;
```

---

## Configuration

Edit `docker-compose.yml` to change settings:

```yaml
environment:
  SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/job_scheduler
  SPRING_DATASOURCE_USERNAME: scheduler_user
  SPRING_DATASOURCE_PASSWORD: scheduler_password
  JAVA_OPTS: -Xmx512m  # Increase memory if needed
```

---

## Troubleshooting

### Service won't start
```bash
docker-compose logs app
docker-compose down -v
docker-compose up --build
```

### Database connection error
```bash
docker-compose ps
docker-compose exec postgres pg_isready
```

### Jobs not running
- Verify they exist: `curl http://localhost:8080/api/jobs`
- Check they're ACTIVE (not paused)
- Look at logs: `docker-compose logs app | grep error`
- Remember: jobs run on the next poll (up to 10 seconds delay)

---

## FAQs

**Q: How many jobs can one instance handle?**  
A: ~100 concurrent jobs per instance. Add more instances to handle more.

**Q: Can I run Python/shell scripts?**  
A: Yes! Use `python /path/to/script.py` or `bash /path/to/script.sh` as the command.

**Q: What happens if a job fails?**  
A: It's logged with the error message. View the execution history to see what went wrong. Fix and it'll run again next time.

**Q: Can I run multiple instances on one server?**  
A: Yes, on different ports. Or use `docker-compose up --scale app=3` and put Nginx/HAProxy in front.

**Q: How do I back up my jobs?**  
A: `pg_dump job_scheduler > backup.sql` backs up everything.

**Q: Can I trigger a job manually (outside its schedule)?**  
A: Yes: `curl -X POST http://localhost:8080/api/jobs/{id}/trigger`

---

## Cleanup

```bash
# Stop everything (keep data)
docker-compose down

# Stop and erase data
docker-compose down -v

# Clean up unused Docker stuff
docker system prune
```

---

## Under the Hood

- **Polling**: Every 10 seconds, the scheduler checks if any jobs are due
- **Locking**: Database locks ensure a job only runs once, even with multiple instances
- **Execution**: Jobs run in parallel (up to 100 per instance)
- **Persistence**: Everything is logged—job definitions, execution times, outputs, errors

---

## Next Steps

1. Start it: `docker-compose up -d`
2. Open the dashboard: `http://localhost:8080/dashboard.html`
3. Create a job
4. Watch it run!

---

**Questions?** Check the logs or read `SYSTEM_DESIGN.md` for architecture details.
