package io.github.carlosliszt.raven.domain.message;

public final class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException() {
        super("Idempotency-Key was already used for a different message");
    }
}
