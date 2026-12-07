package io.github.kosugyeong.reservation.detail;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 로컬 시연용 가짜 외부 서비스. 지연 · 실패율을 바꿔 가며 상세 화면이 어떻게 버티는지 볼 수 있다.
 *
 * <pre>
 * curl -X PUT localhost:8080/fake/chaos/rating -H 'Content-Type: application/json' -d '{"delayMs":2000,"failureRate":0}'
 * </pre>
 */
@RestController
@RequestMapping("/fake")
@ConditionalOnProperty(name = "detail.fake-external.enabled", havingValue = "true")
class FakeExternalController {

	record Chaos(long delayMs, double failureRate) {
	}

	private static final Chaos CALM = new Chaos(0, 0);

	private final Map<String, Chaos> chaos = new ConcurrentHashMap<>();

	@GetMapping("/ratings/{id}")
	Rating rating(@PathVariable long id) {
		disturb("rating");
		return new Rating(3.5 + (id % 15) / 10.0, (int) (id * 37 % 500));
	}

	@GetMapping("/prices/{id}")
	Price price(@PathVariable long id) {
		disturb("pricing");
		return new Price(10_000 + (id % 10) * 1_000, "KRW");
	}

	@PutMapping("/chaos/{service}")
	Chaos set(@PathVariable String service, @RequestBody Chaos value) {
		chaos.put(service, value);
		return value;
	}

	private void disturb(String service) {
		Chaos current = chaos.getOrDefault(service, CALM);
		if (current.delayMs() > 0) {
			try {
				Thread.sleep(current.delayMs());
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		if (ThreadLocalRandom.current().nextDouble() < current.failureRate()) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "fake failure");
		}
	}

}
