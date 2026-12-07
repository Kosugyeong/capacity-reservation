package io.github.kosugyeong.reservation.detail;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import io.github.kosugyeong.reservation.application.UsageService;

/**
 * 상세 화면에 보여 줄 하루 사용 현황. 상세 화면은 읽기가 매우 많아서 캐시한다.
 *
 * <p>캐시 값은 "보여 주기"에만 쓴다. 예약을 받을지는 캐시를 보지 않고 늘 DB 를 잠근 뒤 판정한다.
 * 그래서 캐시가 잠깐 낡아도 초과 예약은 생기지 않는다.</p>
 */
@Service
public class UsageSnapshotService {

	private final UsageService usage;

	private final ZoneId zone;

	UsageSnapshotService(UsageService usage, DetailProperties properties) {
		this.usage = usage;
		this.zone = properties.zoneId();
	}

	@Cacheable(cacheNames = CacheNames.USAGE,
			key = "T(io.github.kosugyeong.reservation.detail.UsageSnapshotService).key(#resourceId, #day)")
	public UsageSnapshot daily(long resourceId, LocalDate day) {
		Instant from = day.atStartOfDay(zone).toInstant();
		Instant to = day.plusDays(1).atStartOfDay(zone).toInstant();
		UsageService.Usage result = usage.peak(resourceId, from, to);
		return new UsageSnapshot(day, result.capacity(), result.peak(), result.available());
	}

	public static String key(long resourceId, LocalDate day) {
		return resourceId + ":" + day;
	}

}
