package io.github.kosugyeong.reservation.detail;

import org.springframework.web.client.HttpClientErrorException;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

final class CircuitBreakers {

	private CircuitBreakers() {
	}

	static CircuitBreaker create(CircuitBreakerRegistry registry, String name, ExternalProperties.Breaker settings) {
		CircuitBreakerConfig config = CircuitBreakerConfig.custom()
			.slidingWindowType(SlidingWindowType.COUNT_BASED)
			.slidingWindowSize(settings.slidingWindowSize())
			.minimumNumberOfCalls(settings.minimumNumberOfCalls())
			.failureRateThreshold(settings.failureRateThreshold())
			.waitDurationInOpenState(settings.waitInOpenState())
			.permittedNumberOfCallsInHalfOpenState(settings.permittedCallsInHalfOpen())
			// 4xx(없는 자원 등)는 요청이 잘못된 것이지 상대 서비스가 고장 난 게 아니다 → 실패율에 넣지 않는다
			.ignoreExceptions(HttpClientErrorException.class)
			.build();
		return registry.circuitBreaker(name, config);
	}

}
