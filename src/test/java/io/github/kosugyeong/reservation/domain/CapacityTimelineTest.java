package io.github.kosugyeong.reservation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class CapacityTimelineTest {

	private static Instant at(int hour) {
		return Instant.parse("2030-01-01T00:00:00Z").plusSeconds(hour * 3600L);
	}

	private static Interval interval(int fromHour, int toHour, int units) {
		return new Interval(at(fromHour), at(toHour), units);
	}

	@Test
	void 예약이_없으면_0() {
		assertThat(CapacityTimeline.peakUsage(List.of(), at(9), at(18))).isZero();
	}

	@Test
	void 서로_겹치지_않는_예약은_더하지_않는다() {
		// 단순 합계라면 3 + 4 = 7 이지만 9~10시와 10~11시는 동시에 쓰이지 않는다
		List<Interval> intervals = List.of(interval(9, 10, 3), interval(10, 11, 4));

		assertThat(CapacityTimeline.peakUsage(intervals, at(9), at(11))).isEqualTo(4);
	}

	@Test
	void 겹치는_순간의_합이_최댓값이다() {
		// 9~12시 2, 10~11시 3, 11~13시 4 → 11~12시에 2 + 4 = 6, 10~11시에 2 + 3 = 5
		List<Interval> intervals = List.of(interval(9, 12, 2), interval(10, 11, 3), interval(11, 13, 4));

		assertThat(CapacityTimeline.peakUsage(intervals, at(9), at(13))).isEqualTo(6);
	}

	@Test
	void 조회_창_밖은_세지_않는다() {
		// 11~13시 예약은 9~11시 창과 끝이 맞닿을 뿐 겹치지 않는다
		List<Interval> intervals = List.of(interval(9, 12, 2), interval(11, 13, 4));

		assertThat(CapacityTimeline.peakUsage(intervals, at(9), at(11))).isEqualTo(2);
	}

}
