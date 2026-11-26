package io.github.kosugyeong.reservation.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.kosugyeong.reservation.TestcontainersConfiguration;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;
import io.github.kosugyeong.reservation.support.Concurrently;
import io.github.kosugyeong.reservation.support.Concurrently.Outcome;
import io.github.kosugyeong.reservation.support.Counters;
import io.micrometer.core.instrument.MeterRegistry;

/** 데드락은 재시도로 "흡수"할 수는 있다. 하지만 그만큼 기다리고 다시 하는 비용을 낸다 — 예방(정렬)이 먼저다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "reservation.demo.between-locks-delay=300ms", "reservation.retry.max-attempts=3" })
class DeadlockRetryTest {

	@Autowired
	ReservationService reservations;

	@Autowired
	ResourceRepository resources;

	@Autowired
	MeterRegistry registry;

	@Test
	void 데드락으로_되돌려진_요청은_새_트랜잭션으로_다시_시도해_성공한다() throws Exception {
		long a = resources.save(new Resource("A", 10)).getId();
		long b = resources.save(new Resource("B", 10)).getId();
		Instant start = Instant.parse("2030-01-01T09:00:00Z");
		Instant end = Instant.parse("2030-01-01T10:00:00Z");
		ReserveCommand ab = new ReserveCommand(start, end,
				List.of(new ReserveCommand.Item(a, 1), new ReserveCommand.Item(b, 1)));
		ReserveCommand ba = new ReserveCommand(start, end,
				List.of(new ReserveCommand.Item(b, 1), new ReserveCommand.Item(a, 1)));
		double before = Counters.transientFailures(registry, "UNSORTED", "DEADLOCK");

		List<Outcome<ReservationView>> outcomes = Concurrently.run(2,
				i -> () -> reservations.reserve(i == 0 ? ab : ba, LockStrategy.UNSORTED));

		assertThat(outcomes).allSatisfy(o -> assertThat(o.succeeded()).isTrue());
		assertThat(Counters.transientFailures(registry, "UNSORTED", "DEADLOCK")).isGreaterThan(before);
	}

}
