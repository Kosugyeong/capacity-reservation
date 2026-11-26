package io.github.kosugyeong.reservation.application;

/** 데드락 · 직렬화 실패가 재시도 횟수를 다 쓰도록 계속됐다. */
public class LockConflictException extends RuntimeException {

	private final TransientFailure failure;

	private final int attempts;

	public LockConflictException(TransientFailure failure, int attempts, Throwable cause) {
		super("동시 요청과 충돌해 %d번 시도했지만 실패했습니다(%s).".formatted(attempts, failure), cause);
		this.failure = failure;
		this.attempts = attempts;
	}

	public TransientFailure getFailure() {
		return failure;
	}

	public int getAttempts() {
		return attempts;
	}

}
