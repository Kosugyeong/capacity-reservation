package io.github.kosugyeong.reservation.application;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** 전략별 결과와 재시도 원인을 센다. /actuator/metrics 와 부하 테스트 비교에 쓴다. */
@Component
public class ReservationMetrics {

	public static final String REQUESTS = "reservation.requests";

	public static final String TRANSIENT_FAILURES = "reservation.transient.failures";

	private final MeterRegistry registry;

	ReservationMetrics(MeterRegistry registry) {
		this.registry = registry;
	}

	void outcome(LockStrategy strategy, String outcome) {
		Counter.builder(REQUESTS).tag("strategy", strategy.name()).tag("outcome", outcome).register(registry).increment();
	}

	void transientFailure(LockStrategy strategy, TransientFailure failure) {
		Counter.builder(TRANSIENT_FAILURES)
			.tag("strategy", strategy.name())
			.tag("kind", failure.name())
			.register(registry)
			.increment();
	}

}
