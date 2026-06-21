package com.scheduler.exception;

public class InvalidCronException extends RuntimeException {
    public InvalidCronException(String message) {
        super(message);
    }

    public InvalidCronException(String message, Throwable cause) {
        super(message, cause);
    }
}
