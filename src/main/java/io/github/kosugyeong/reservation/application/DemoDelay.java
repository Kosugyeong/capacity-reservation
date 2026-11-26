package io.github.kosugyeong.reservation.application;

import java.time.Duration;

import org.springframework.stereotype.Component;

/**
 * 경쟁 구간을 일부러 넓힌다. 실제 서비스에서는 이 틈이 매우 짧아 가끔만 문제가 되지만,
 * 테스트에서는 매번 재현돼야 하므로 지연을 넣어 확인과 쓰기, 잠금과 잠금 사이를 벌린다.
 */
@Component
class DemoDelay {

	private final Duration checkToWrite;

	private final Duration betweenLocks;

	DemoDelay(ReservationProperties properties) {
		this.checkToWrite = properties.demo().checkToWriteDelay();
		this.betweenLocks = properties.demo().betweenLocksDelay();
	}

	void beforeWrite() {
		sleep(checkToWrite);
	}

	void betweenLocks() {
		sleep(betweenLocks);
	}

	private static void sleep(Duration duration) {
		if (duration.isZero()) {
			return;
		}
		try {
			Thread.sleep(duration);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("대기 중 인터럽트", e);
		}
	}

}
