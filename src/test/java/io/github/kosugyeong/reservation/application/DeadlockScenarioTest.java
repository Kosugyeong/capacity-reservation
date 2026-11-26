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

/**
 * 요청 1 은 [A, B], 요청 2 는 [B, A] 순서로 두 자원을 함께 예약한다.
 * 잠금과 잠금 사이에 300ms 를 두어, 둘이 하나씩 쥔 채 서로의 것을 기다리게 만든다.
 * 재시도는 끈다(1회) — 데드락이 그대로 드러나게.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "reservation.demo.between-locks-delay=300ms", "reservation.retry.max-attempts=1" })
class DeadlockScenarioTest {

	private static final Instant START = Instant.parse("2030-01-01T09:00:00Z");

	private static final Instant END = Instant.parse("2030-01-01T10:00:00Z");

	@Autowired
	ReservationService reservations;

	@Autowired
	ResourceRepository resources;

	@Test
	void 요청마다_다른_순서로_잠그면_데드락으로_한쪽이_되돌려진다() throws Exception {
		List<Outcome<ReservationView>> outcomes = reserveInOppositeOrders(LockStrategy.UNSORTED);

		assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
		assertThat(outcomes).filteredOn(o -> !o.succeeded())
			.singleElement()
			.satisfies(o -> assertThat(o.error()).isInstanceOfSatisfying(LockConflictException.class,
					e -> assertThat(e.getFailure()).isEqualTo(TransientFailure.DEADLOCK)));
	}

	@Test
	void 같은_순서로_잠그면_순환_대기가_없어_둘_다_성공한다() throws Exception {
		List<Outcome<ReservationView>> outcomes = reserveInOppositeOrders(LockStrategy.SORTED);

		assertThat(outcomes).allSatisfy(o -> assertThat(o.succeeded()).isTrue());
	}

	private List<Outcome<ReservationView>> reserveInOppositeOrders(LockStrategy strategy) throws Exception {
		long a = resources.save(new Resource("A", 10)).getId();
		long b = resources.save(new Resource("B", 10)).getId();
		ReserveCommand ab = new ReserveCommand(START, END,
				List.of(new ReserveCommand.Item(a, 1), new ReserveCommand.Item(b, 1)));
		ReserveCommand ba = new ReserveCommand(START, END,
				List.of(new ReserveCommand.Item(b, 1), new ReserveCommand.Item(a, 1)));
		return Concurrently.run(2, i -> () -> reservations.reserve(i == 0 ? ab : ba, strategy));
	}

}
