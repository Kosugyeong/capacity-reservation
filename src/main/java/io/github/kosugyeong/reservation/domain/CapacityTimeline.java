package io.github.kosugyeong.reservation.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 겹치는 예약들로 "가장 붐비는 순간의 사용량"을 구한다.
 *
 * <p>겹치는 예약을 단순히 모두 더하면, 서로는 겹치지 않는 예약(9~10시, 10~11시)까지 더해져
 * 실제보다 붐빈다고 판단한다. 시작에 +, 끝에 − 를 찍고 시간순으로 훑으면(스윕 라인)
 * 실제 최대 동시 사용량을 O(n log n) 에 구할 수 있다.</p>
 */
public final class CapacityTimeline {

	private CapacityTimeline() {
	}

	/** [from, to) 구간 안에서 동시에 쓰이는 양의 최댓값. */
	public static int peakUsage(List<Interval> intervals, Instant from, Instant to) {
		record Event(Instant at, int delta) {
		}

		List<Event> events = new ArrayList<>(intervals.size() * 2);
		for (Interval interval : intervals) {
			Instant start = max(interval.start(), from);
			Instant end = min(interval.end(), to);
			if (!start.isBefore(end)) {
				continue; // 창 밖의 예약
			}
			events.add(new Event(start, interval.units()));
			events.add(new Event(end, -interval.units()));
		}
		// 같은 시각이면 빠지는 것(−)을 먼저: 10시에 끝나는 예약과 10시에 시작하는 예약은 겹치지 않는다
		events.sort(Comparator.comparing(Event::at).thenComparingInt(Event::delta));

		int current = 0;
		int peak = 0;
		for (Event event : events) {
			current += event.delta();
			peak = Math.max(peak, current);
		}
		return peak;
	}

	private static Instant max(Instant a, Instant b) {
		return a.isAfter(b) ? a : b;
	}

	private static Instant min(Instant a, Instant b) {
		return a.isBefore(b) ? a : b;
	}

}
