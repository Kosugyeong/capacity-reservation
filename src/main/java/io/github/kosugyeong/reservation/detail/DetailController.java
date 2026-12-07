package io.github.kosugyeong.reservation.detail;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DetailController {

	private final ResourceDetailService details;

	private final GuardedClient<Rating> rating;

	private final GuardedClient<Price> pricing;

	private final ZoneId zone;

	DetailController(ResourceDetailService details, @Qualifier("ratingClient") GuardedClient<Rating> rating,
			@Qualifier("pricingClient") GuardedClient<Price> pricing, DetailProperties properties) {
		this.details = details;
		this.rating = rating;
		this.pricing = pricing;
		this.zone = properties.zoneId();
	}

	/** 자원 상세. 자원이 있으면 일부 칸이 실패해도 늘 200 이고, 칸마다 status 로 상태를 알린다. */
	@GetMapping("/api/resources/{id}/detail")
	ResourceDetail detail(@PathVariable long id,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return details.get(id, date == null ? LocalDate.now(zone) : date);
	}

	/** 서킷 상태 보기(시연 · 운영 확인용). CLOSED · OPEN · HALF_OPEN */
	@GetMapping("/api/ops/circuit-breakers")
	Map<String, String> circuitBreakers() {
		return Map.of("rating", rating.state().name(), "pricing", pricing.state().name());
	}

}
