package io.github.carlosliszt.raven.domain.message;

public final class MessageTooLargeException extends RuntimeException {

    public MessageTooLargeException(long limit) {
        super("Message is larger than " + limit + " bytes");
    }
}
