package io.github.kosugyeong.reservation.application;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.kosugyeong.reservation.domain.CapacityExceededException;
import io.github.kosugyeong.reservation.domain.CapacityTimeline;
import io.github.kosugyeong.reservation.domain.Interval;
import io.github.kosugyeong.reservation.domain.Reservation;
import io.github.kosugyeong.reservation.domain.ReservationStatus;
import io.github.kosugyeong.reservation.persistence.ReservationItemRepository;
import io.github.kosugyeong.reservation.persistence.ReservationRepository;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;

/**
 * 예약 한 건을 한 트랜잭션 안에서 처리한다: 잠금 → 용량 확인 → 저장.
 * 트랜잭션 경계와 격리 수준은 호출하는 {@link ReservationService} 가 전략에 맞게 연다.
 */
@Component
class ReservationWriter {

	private final ResourceRepository resources;

	private final ReservationRepository reservations;

	private final ReservationItemRepository items;

	private final DemoDelay demoDelay;

	ReservationWriter(ResourceRepository resources, ReservationRepository reservations, ReservationItemRepository items,
			DemoDelay demoDelay) {
		this.resources = resources;
		this.reservations = reservations;
		this.items = items;
		this.demoDelay = demoDelay;
	}

	ReservationView write(ReserveCommand command, LockStrategy strategy) {
		lock(command.resourceIds(), strategy);

		// 잠금을 쥔 뒤에 읽어야 다른 요청이 방금 넣은 예약까지 보인다(READ COMMITTED 는 문장마다 새 스냅샷)
		Map<Long, Resource> byId = loadAll(command.resourceIds());
		for (ReserveCommand.Item item : command.items()) {
			Resource resource = byId.get(item.resourceId());
			List<Interval> overlapping = items.findOverlapping(resource.getId(), ReservationStatus.CONFIRMED,
					command.startAt(), command.endAt());
			int peak = CapacityTimeline.peakUsage(overlapping, command.startAt(), command.endAt());
			if (peak + item.units() > resource.getCapacity()) {
				throw new CapacityExceededException(resource.getId(), item.units(), resource.getCapacity() - peak);
			}
		}

		demoDelay.beforeWrite();

		Reservation reservation = Reservation.confirmed(command.startAt(), command.endAt());
		command.items().forEach(item -> reservation.addItem(item.resourceId(), item.units()));
		return ReservationView.from(reservations.saveAndFlush(reservation));
	}

	private void lock(List<Long> resourceIds, LockStrategy strategy) {
		switch (strategy) {
			case NONE, SERIALIZABLE -> {
				// 잠그지 않는다
			}
			case SORTED -> {
				List<Long> locked = resources.lockAllInIdOrder(resourceIds.stream().sorted().toList());
				requireAllFound(resourceIds, locked);
			}
			case UNSORTED -> {
				for (Long id : resourceIds) {
					resources.lockOne(id).orElseThrow(() -> notFound(Set.of(id)));
					demoDelay.betweenLocks();
				}
			}
		}
	}

	private Map<Long, Resource> loadAll(List<Long> ids) {
		Map<Long, Resource> byId = resources.findAllById(ids)
			.stream()
			.collect(Collectors.toMap(Resource::getId, Function.identity()));
		requireAllFound(ids, byId.keySet());
		return byId;
	}

	private static void requireAllFound(List<Long> requested, java.util.Collection<Long> found) {
		Set<Long> missing = new HashSet<>(requested);
		missing.removeAll(found);
		if (!missing.isEmpty()) {
			throw notFound(missing);
		}
	}

	private static NotFoundException notFound(Set<Long> ids) {
		return new NotFoundException("자원을 찾을 수 없습니다: " + ids);
	}

}
