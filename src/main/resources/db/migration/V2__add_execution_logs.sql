-- Enhance job_executions table with comprehensive logging
ALTER TABLE job_executions
ADD COLUMN execution_output TEXT,
ADD COLUMN exit_code INTEGER,
ADD COLUMN instance_id VARCHAR(255),
ADD COLUMN retries_attempted INTEGER DEFAULT 0,
ADD COLUMN retry_delay_ms BIGINT,
ADD COLUMN log_level VARCHAR(50) DEFAULT 'INFO',
ADD COLUMN stack_trace TEXT;

-- Create job execution logs table for detailed step-by-step logging
CREATE TABLE IF NOT EXISTS job_execution_logs (
    id BIGSERIAL PRIMARY KEY,
    job_execution_id UUID NOT NULL,
    log_level VARCHAR(50) NOT NULL,
    log_message TEXT NOT NULL,
    timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_job_execution FOREIGN KEY (job_execution_id) REFERENCES job_executions(id) ON DELETE CASCADE
);

-- Create job lock tracking table for monitoring distributed locks
CREATE TABLE IF NOT EXISTS job_locks (
    job_id UUID PRIMARY KEY,
    instance_id VARCHAR(255) NOT NULL,
    acquired_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_job_lock FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE CASCADE
);

-- Indexes for performance
CREATE INDEX idx_job_execution_logs_job_execution_id ON job_execution_logs(job_execution_id);
CREATE INDEX idx_job_execution_logs_timestamp ON job_execution_logs(timestamp DESC);
CREATE INDEX idx_job_execution_logs_level ON job_execution_logs(log_level);
CREATE INDEX idx_job_locks_instance_id ON job_locks(instance_id);
CREATE INDEX idx_job_locks_expires_at ON job_locks(expires_at);

-- Add composite indexes for query optimization
CREATE INDEX idx_job_executions_job_id_created_at ON job_executions(job_id, created_at DESC);
CREATE INDEX idx_job_executions_status_started_at ON job_executions(status, started_at DESC);
