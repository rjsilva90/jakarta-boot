package io.github.jakartaboot.api;

public class JakartaBootException extends RuntimeException {
    public JakartaBootException(String message) {
        super(message);
    }

    public JakartaBootException(String message, Throwable cause) {
        super(message, cause);
    }
}
