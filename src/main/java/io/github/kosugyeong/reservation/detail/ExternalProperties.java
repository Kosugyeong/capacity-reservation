package io.github.kosugyeong.reservation.detail;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 상세 화면이 부르는 외부 서비스(평점 · 가격). 서비스마다 타임아웃과 서킷 브레이커를 따로 둔다. */
@ConfigurationProperties("external")
public record ExternalProperties(@DefaultValue Service rating, @DefaultValue Service pricing) {

	/**
	 * @param connectTimeout 연결이 안 되면 빨리 포기한다
	 * @param readTimeout 응답을 기다리는 최대 시간. 상대가 느려지면 우리 스레드 · 연결이 묶이지 않게 끊는다
	 */
	public record Service(@DefaultValue("http://localhost:8080/fake") String baseUrl,
			@DefaultValue("200ms") Duration connectTimeout, @DefaultValue("300ms") Duration readTimeout,
			@DefaultValue Breaker circuitBreaker) {

	}

	/**
	 * 최근 slidingWindowSize 번 호출 중 실패율이 failureRateThreshold(%) 이상이면 서킷을 연다.
	 * 열린 동안은 상대를 부르지 않고 바로 실패(빠른 실패) → waitInOpenState 뒤 몇 번만 시험해 보고 닫을지 정한다.
	 */
	public record Breaker(@DefaultValue("50") float failureRateThreshold, @DefaultValue("10") int slidingWindowSize,
			@DefaultValue("5") int minimumNumberOfCalls, @DefaultValue("10s") Duration waitInOpenState,
			@DefaultValue("2") int permittedCallsInHalfOpen) {

	}

}
