package com.scheduler.exception;

import java.time.ZonedDateTime;

public record ErrorResponse(String error, String path, ZonedDateTime timestamp) {}
