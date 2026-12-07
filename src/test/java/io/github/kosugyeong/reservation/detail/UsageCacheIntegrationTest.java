package io.github.kosugyeong.reservation.detail;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;

import io.github.kosugyeong.reservation.TestcontainersConfiguration;
import io.github.kosugyeong.reservation.application.LockStrategy;
import io.github.kosugyeong.reservation.application.ReservationService;
import io.github.kosugyeong.reservation.application.ReserveCommand;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;

/** 실제 PostgreSQL + Redis(Testcontainers). 사용 현황이 캐시되고, 예약이 커밋되면 그 캐시가 지워지는지. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "detail.fake-external.enabled=false")
class UsageCacheIntegrationTest {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private static final LocalDate DAY = LocalDate.of(2030, 1, 1);

	@Autowired
	ResourceDetailService details;

	@Autowired
	ReservationService reservations;

	@Autowired
	ResourceRepository resources;

	@Autowired
	CacheManager cacheManager;

	@Test
	void 사용_현황은_캐시되고_예약이_커밋되면_지워져_새_값이_보인다() {
		long resourceId = resources.save(new Resource("회의실", 10)).getId();

		assertThat(details.get(resourceId, DAY).usage().data().peak()).isZero();
		assertThat(cacheManager.getCache(CacheNames.USAGE).get(UsageSnapshotService.key(resourceId, DAY)))
			.as("첫 조회 결과가 Redis 에 들어갔다")
			.isNotNull();

		reservations.reserve(new ReserveCommand(seoul(9), seoul(10), List.of(new ReserveCommand.Item(resourceId, 4))),
				LockStrategy.SORTED);

		assertThat(cacheManager.getCache(CacheNames.USAGE).get(UsageSnapshotService.key(resourceId, DAY)))
			.as("예약 커밋 뒤 그날 캐시가 지워졌다")
			.isNull();
		assertThat(details.get(resourceId, DAY).usage().data().peak()).isEqualTo(4);
	}

	private static java.time.Instant seoul(int hour) {
		return ZonedDateTime.of(DAY.atTime(hour, 0), SEOUL).toInstant();
	}

}
