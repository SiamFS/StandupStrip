package com.siamcode.backend.service.ai;

/**
 * The chat API answered, but not with a usable summary (for example empty content because
 * reasoning used up the token budget). The message names the model and finish reason only.
 */
public class AiCallException extends RuntimeException {

    public AiCallException(String message) {
        super(message);
    }
}
