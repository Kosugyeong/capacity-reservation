package io.github.kosugyeong.reservation.application;

import java.time.Instant;
import java.util.List;

/**
 * 예약이 생기거나 취소되어 커밋까지 끝났다. 화면용 캐시를 지우는 쪽이 듣는다.
 * 예약 쪽은 누가 무엇을 캐시하는지 몰라도 된다.
 */
public record ReservationChangedEvent(List<Long> resourceIds, Instant startAt, Instant endAt) {

	static ReservationChangedEvent of(ReservationView reservation) {
		return new ReservationChangedEvent(reservation.items().stream().map(ReservationView.Item::resourceId).toList(),
				reservation.startAt(), reservation.endAt());
	}

}
