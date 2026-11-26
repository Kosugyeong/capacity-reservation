package io.github.kosugyeong.reservation.application;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;

public record ReserveCommand(Instant startAt, Instant endAt, List<Item> items) {

	public record Item(long resourceId, int units) {

		public Item {
			if (units <= 0) {
				throw new IllegalArgumentException("units 는 1 이상이어야 합니다.");
			}
		}

	}

	public ReserveCommand {
		if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
			throw new IllegalArgumentException("startAt 은 endAt 보다 앞이어야 합니다.");
		}
		if (items == null || items.isEmpty()) {
			throw new IllegalArgumentException("예약할 자원이 없습니다.");
		}
		if (new HashSet<>(items.stream().map(Item::resourceId).toList()).size() != items.size()) {
			throw new IllegalArgumentException("같은 자원을 두 번 적을 수 없습니다.");
		}
		items = List.copyOf(items);
	}

	/** 요청에 적힌 순서 그대로의 자원 id. */
	public List<Long> resourceIds() {
		return items.stream().map(Item::resourceId).toList();
	}

}
