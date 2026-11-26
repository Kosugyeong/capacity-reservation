package io.github.kosugyeong.reservation.support;

import io.github.kosugyeong.reservation.application.ReservationMetrics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

public final class Counters {

	private Counters() {
	}

	public static double transientFailures(MeterRegistry registry, String strategy, String kind) {
		Counter counter = registry.find(ReservationMetrics.TRANSIENT_FAILURES)
			.tag("strategy", strategy)
			.tag("kind", kind)
			.counter();
		return counter == null ? 0 : counter.count();
	}

}
