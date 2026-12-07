package io.github.kosugyeong.reservation.detail;

import java.time.LocalDate;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.github.kosugyeong.reservation.application.ReservationChangedEvent;

/**
 * 예약 · 취소가 커밋된 "뒤에" 그 기간의 사용 현황 캐시를 지운다.
 *
 * <p>커밋 전에 지우면, 그 틈에 다른 요청이 옛 값을 DB 에서 읽어 캐시에 다시 넣을 수 있다.
 * 값을 고쳐 넣지 않고 지우기만 하는 이유도 같다 — 동시 갱신 순서가 꼬이면 옛 값이 마지막에 남는다.
 * 그래도 남는 아주 짧은 틈은 TTL(30초)이 마지막 안전망이다.</p>
 */
@Component
public class UsageCacheEvictor {

	private static final Logger log = LoggerFactory.getLogger(UsageCacheEvictor.class);

	/** 아주 긴 예약이 와도 한 번에 지우는 날 수를 제한한다. 넘는 날은 TTL 로 사라진다. */
	private static final int MAX_DAYS = 62;

	private final CacheManager cacheManager;

	private final ZoneId zone;

	UsageCacheEvictor(CacheManager cacheManager, DetailProperties properties) {
		this.cacheManager = cacheManager;
		this.zone = properties.zoneId();
	}

	@EventListener
	public void on(ReservationChangedEvent event) {
		Cache cache = cacheManager.getCache(CacheNames.USAGE);
		if (cache == null) {
			return;
		}
		LocalDate first = event.startAt().atZone(zone).toLocalDate();
		LocalDate last = event.endAt().minusNanos(1).atZone(zone).toLocalDate(); // 끝은 포함하지 않는다
		int days = 0;
		for (LocalDate day = first; !day.isAfter(last) && days < MAX_DAYS; day = day.plusDays(1), days++) {
			for (Long resourceId : event.resourceIds()) {
				try {
					cache.evict(UsageSnapshotService.key(resourceId, day));
				}
				catch (RuntimeException e) {
					// 캐시가 죽어도 예약은 이미 커밋됐다. 실패를 사용자에게 돌려주지 않고 TTL 에 맡긴다
					log.warn("사용 현황 캐시 삭제 실패 resourceId={} day={}: {}", resourceId, day, e.toString());
				}
			}
		}
	}

}
