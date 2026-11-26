package io.github.kosugyeong.reservation.domain;

/** 이 예약을 받으면 어느 순간 사용량이 용량을 넘는다. */
public class CapacityExceededException extends RuntimeException {

	private final long resourceId;

	private final int requested;

	private final int available;

	public CapacityExceededException(long resourceId, int requested, int available) {
		super("자원 %d 의 남은 용량은 %d 인데 %d 를 요청했습니다.".formatted(resourceId, available, requested));
		this.resourceId = resourceId;
		this.requested = requested;
		this.available = available;
	}

	public long getResourceId() {
		return resourceId;
	}

	public int getRequested() {
		return requested;
	}

	public int getAvailable() {
		return available;
	}

}
