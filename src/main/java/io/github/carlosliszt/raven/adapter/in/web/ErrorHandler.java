/*
 * Copyright (c) 2026 Carlos Miguel
 * SPDX-License-Identifier: MIT
 */
package io.github.carlosliszt.raven.adapter.in.web;

import io.github.carlosliszt.raven.domain.InvalidRequestException;
import io.github.carlosliszt.raven.domain.NotFoundException;
import io.github.carlosliszt.raven.domain.message.IdempotencyConflictException;
import io.github.carlosliszt.raven.domain.message.MessageTooLargeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the exceptions of the domain into HTTP answers.
 *
 * @author Carlos Miguel
 * @since 1.0.0
 */
@RestControllerAdvice
class ErrorHandler {

    @ExceptionHandler
    ProblemDetail invalid(InvalidRequestException exception) {
        return problem(HttpStatus.BAD_REQUEST, exception);
    }

    @ExceptionHandler
    ProblemDetail notFound(NotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, exception);
    }

    @ExceptionHandler
    ProblemDetail conflict(IdempotencyConflictException exception) {
        return problem(HttpStatus.CONFLICT, exception);
    }

    @ExceptionHandler
    ProblemDetail tooLarge(MessageTooLargeException exception) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, exception);
    }

    private static ProblemDetail problem(HttpStatus status, Exception exception) {
        return ProblemDetail.forStatusAndDetail(status, exception.getMessage());
    }
}
