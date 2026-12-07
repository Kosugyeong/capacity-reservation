package io.github.kosugyeong.reservation.detail;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import io.github.kosugyeong.reservation.application.ReservationChangedEvent;

class UsageCacheEvictorTest {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private Cache cache;

	private UsageCacheEvictor evictor;

	@BeforeEach
	void setUp() {
		ConcurrentMapCacheManager manager = new ConcurrentMapCacheManager(CacheNames.USAGE);
		cache = manager.getCache(CacheNames.USAGE);
		evictor = new UsageCacheEvictor(manager,
				new DetailProperties("Asia/Seoul", Duration.ofMillis(800), Duration.ofSeconds(30), Duration.ofHours(1)));
		for (long resourceId : List.of(1L, 2L)) {
			for (int day = 1; day <= 3; day++) {
				cache.put(UsageSnapshotService.key(resourceId, LocalDate.of(2030, 1, day)), "cached");
			}
		}
	}

	@Test
	void 예약이_걸친_날짜와_자원의_캐시만_지운다() {
		// 서울 시각 1일 23시 ~ 2일 01시: 1일과 2일에 걸친다
		evictor.on(new ReservationChangedEvent(List.of(1L), seoul(1, 23), seoul(2, 1)));

		assertThat(cache.get(UsageSnapshotService.key(1, LocalDate.of(2030, 1, 1)))).isNull();
		assertThat(cache.get(UsageSnapshotService.key(1, LocalDate.of(2030, 1, 2)))).isNull();
		assertThat(cache.get(UsageSnapshotService.key(1, LocalDate.of(2030, 1, 3)))).isNotNull();
		assertThat(cache.get(UsageSnapshotService.key(2, LocalDate.of(2030, 1, 1)))).isNotNull(); // 다른 자원
	}

	@Test
	void 자정에_끝나는_예약은_다음_날을_건드리지_않는다() {
		evictor.on(new ReservationChangedEvent(List.of(1L), seoul(1, 22), seoul(2, 0)));

		assertThat(cache.get(UsageSnapshotService.key(1, LocalDate.of(2030, 1, 1)))).isNull();
		assertThat(cache.get(UsageSnapshotService.key(1, LocalDate.of(2030, 1, 2)))).isNotNull();
	}

	private static java.time.Instant seoul(int day, int hour) {
		return ZonedDateTime.of(2030, 1, day, hour, 0, 0, 0, SEOUL).toInstant();
	}

}
