package com.academiax.enrollment.exception;

public class DownstreamServiceUnavailableException extends RuntimeException {
    public DownstreamServiceUnavailableException(String service, Throwable cause) {
        super(service + " is temporarily unavailable. Please try again shortly.", cause);
    }
}
