package io.github.kosugyeong.reservation.application;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.kosugyeong.reservation.domain.CapacityTimeline;
import io.github.kosugyeong.reservation.domain.ReservationStatus;
import io.github.kosugyeong.reservation.persistence.ReservationItemRepository;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;

/** 기간 안 최대 사용량. 테스트 · 부하 테스트에서 "용량을 넘은 적이 있나"를 확인하는 데도 쓴다. */
@Service
public class UsageService {

	private final ResourceRepository resources;

	private final ReservationItemRepository items;

	UsageService(ResourceRepository resources, ReservationItemRepository items) {
		this.resources = resources;
		this.items = items;
	}

	public record Usage(long resourceId, int capacity, int peak, int available) {

	}

	@Transactional(readOnly = true)
	public Usage peak(long resourceId, Instant from, Instant to) {
		if (!from.isBefore(to)) {
			throw new IllegalArgumentException("from 은 to 보다 앞이어야 합니다.");
		}
		Resource resource = resources.findById(resourceId)
			.orElseThrow(() -> new NotFoundException("자원을 찾을 수 없습니다: " + resourceId));
		int peak = CapacityTimeline.peakUsage(items.findOverlapping(resourceId, ReservationStatus.CONFIRMED, from, to),
				from, to);
		return new Usage(resourceId, resource.getCapacity(), peak, resource.getCapacity() - peak);
	}

}
