package io.github.kosugyeong.reservation.application;

import java.time.Instant;
import java.util.List;

import io.github.kosugyeong.reservation.domain.Reservation;
import io.github.kosugyeong.reservation.domain.ReservationStatus;

/** 트랜잭션 밖으로 내보내는 읽기 전용 모양. 엔티티를 그대로 내보내면 지연 로딩 · 직렬화 문제가 생긴다. */
public record ReservationView(Long id, Instant startAt, Instant endAt, ReservationStatus status, List<Item> items) {

	public record Item(Long resourceId, int units) {

	}

	static ReservationView from(Reservation reservation) {
		List<Item> items = reservation.getItems().stream().map(i -> new Item(i.getResourceId(), i.getUnits())).toList();
		return new ReservationView(reservation.getId(), reservation.getStartAt(), reservation.getEndAt(),
				reservation.getStatus(), items);
	}

}
