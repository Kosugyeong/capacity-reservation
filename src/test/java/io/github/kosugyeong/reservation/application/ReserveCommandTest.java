package io.github.kosugyeong.reservation.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class ReserveCommandTest {

	private static final Instant NINE = Instant.parse("2030-01-01T09:00:00Z");

	private static final Instant TEN = Instant.parse("2030-01-01T10:00:00Z");

	@Test
	void 시작이_끝보다_늦으면_거부한다() {
		assertThatThrownBy(() -> new ReserveCommand(TEN, NINE, List.of(new ReserveCommand.Item(1, 1))))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void 같은_자원을_두_번_적으면_거부한다() {
		List<ReserveCommand.Item> items = List.of(new ReserveCommand.Item(1, 1), new ReserveCommand.Item(1, 2));

		assertThatThrownBy(() -> new ReserveCommand(NINE, TEN, items)).isInstanceOf(IllegalArgumentException.class);
	}

}
