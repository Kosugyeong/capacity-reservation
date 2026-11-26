package io.github.kosugyeong.reservation.domain;

import java.time.Instant;

/** 반열린 구간 [start, end) 동안 units 만큼 쓴다. 끝과 다음 시작이 같으면 겹치지 않는다. */
public record Interval(Instant start, Instant end, int units) {

	public Interval {
		if (!start.isBefore(end)) {
			throw new IllegalArgumentException("start 는 end 보다 앞이어야 합니다.");
		}
		if (units <= 0) {
			throw new IllegalArgumentException("units 는 1 이상이어야 합니다.");
		}
	}

}
