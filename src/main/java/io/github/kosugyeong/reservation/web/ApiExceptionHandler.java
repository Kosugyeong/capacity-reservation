package io.github.kosugyeong.reservation.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import io.github.kosugyeong.reservation.application.LockConflictException;
import io.github.kosugyeong.reservation.application.NotFoundException;
import io.github.kosugyeong.reservation.domain.CapacityExceededException;

/** 오류는 RFC 9457 Problem Details 로 돌려준다. code 로 클라이언트가 분기한다. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler
	ProblemDetail capacityExceeded(CapacityExceededException e) {
		ProblemDetail problem = problem(HttpStatus.CONFLICT, "CAPACITY_EXCEEDED", e.getMessage());
		problem.setProperty("resourceId", e.getResourceId());
		problem.setProperty("requested", e.getRequested());
		problem.setProperty("available", e.getAvailable());
		return problem;
	}

	/** 재시도해도 계속 충돌함. 잠시 뒤 다시 요청하면 성공할 수 있어 409 로 알린다. */
	@ExceptionHandler
	ProblemDetail lockConflict(LockConflictException e) {
		ProblemDetail problem = problem(HttpStatus.CONFLICT, "LOCK_CONFLICT", e.getMessage());
		problem.setProperty("failure", e.getFailure().name());
		problem.setProperty("attempts", e.getAttempts());
		return problem;
	}

	@ExceptionHandler
	ProblemDetail notFound(NotFoundException e) {
		return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", e.getMessage());
	}

	@ExceptionHandler
	ProblemDetail badRequest(IllegalArgumentException e) {
		return problem(HttpStatus.BAD_REQUEST, "BAD_REQUEST", e.getMessage());
	}

	private static ProblemDetail problem(HttpStatus status, String code, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code);
		return problem;
	}

}
