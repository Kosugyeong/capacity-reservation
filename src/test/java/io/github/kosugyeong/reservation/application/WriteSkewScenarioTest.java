package io.github.kosugyeong.reservation.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import io.github.kosugyeong.reservation.TestcontainersConfiguration;
import io.github.kosugyeong.reservation.domain.CapacityExceededException;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;
import io.github.kosugyeong.reservation.support.Concurrently;
import io.github.kosugyeong.reservation.support.Concurrently.Outcome;
import io.github.kosugyeong.reservation.support.Counters;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * 용량 10 인 자원에 5 짜리 예약 10 건이 동시에 들어온다. 규칙대로라면 2 건만 들어가야 한다.
 * 확인과 쓰기 사이에 150ms 지연을 넣어, 실제로는 드물게 생기는 경쟁을 매번 재현한다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "reservation.demo.check-to-write-delay=150ms", "reservation.retry.max-attempts=20",
		"reservation.retry.base-backoff=10ms" })
class WriteSkewScenarioTest {

	private static final int CAPACITY = 10;

	private static final int UNITS = 5;

	private static final int REQUESTS = 10;

	private static final Instant START = Instant.parse("2030-01-01T09:00:00Z");

	private static final Instant END = Instant.parse("2030-01-01T10:00:00Z");

	@Autowired
	ReservationService reservations;

	@Autowired
	ResourceRepository resources;

	@Autowired
	UsageService usage;

	@Autowired
	MeterRegistry registry;

	@Test
	void 잠그지_않으면_동시에_확인한_요청이_모두_통과해_용량을_넘는다() throws Exception {
		long resourceId = newResource();

		List<Outcome<ReservationView>> outcomes = reserveConcurrently(resourceId, LockStrategy.NONE);

		assertThat(successes(outcomes)).isGreaterThan(CAPACITY / UNITS);
		assertThat(peak(resourceId)).isGreaterThan(CAPACITY); // 초과 예약
	}

	@Test
	void 정렬_잠금이면_정확히_용량만큼만_받고_나머지는_용량_초과로_거절한다() throws Exception {
		long resourceId = newResource();

		List<Outcome<ReservationView>> outcomes = reserveConcurrently(resourceId, LockStrategy.SORTED);

		assertThat(successes(outcomes)).isEqualTo(CAPACITY / UNITS);
		assertThat(outcomes).filteredOn(o -> !o.succeeded())
			.allSatisfy(o -> assertThat(o.error()).isInstanceOf(CapacityExceededException.class));
		assertThat(peak(resourceId)).isEqualTo(CAPACITY);
	}

	@Test
	void SERIALIZABLE이면_DB가_충돌한_트랜잭션을_되돌려_용량을_지킨다() throws Exception {
		long resourceId = newResource();
		double before = Counters.transientFailures(registry, "SERIALIZABLE", "SERIALIZATION");

		List<Outcome<ReservationView>> outcomes = reserveConcurrently(resourceId, LockStrategy.SERIALIZABLE);

		assertThat(successes(outcomes)).isEqualTo(CAPACITY / UNITS);
		assertThat(peak(resourceId)).isEqualTo(CAPACITY);
		// 잠그지 않는 대신 DB 가 직렬화 실패로 되돌린 횟수만큼 재시도했다
		assertThat(Counters.transientFailures(registry, "SERIALIZABLE", "SERIALIZATION")).isGreaterThan(before);
	}

	private List<Outcome<ReservationView>> reserveConcurrently(long resourceId, LockStrategy strategy)
			throws Exception {
		ReserveCommand command = new ReserveCommand(START, END, List.of(new ReserveCommand.Item(resourceId, UNITS)));
		return Concurrently.run(REQUESTS, i -> () -> reservations.reserve(command, strategy));
	}

	private long newResource() {
		return resources.save(new Resource("회의실", CAPACITY)).getId();
	}

	private int peak(long resourceId) {
		return usage.peak(resourceId, START, END).peak();
	}

	private static long successes(List<Outcome<ReservationView>> outcomes) {
		return outcomes.stream().filter(Outcome::succeeded).count();
	}

}
