package io.github.kosugyeong.reservation.detail;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

/**
 * 외부 서비스 호출 하나를 보호한다: 타임아웃(RestClient) → 서킷 브레이커 → 대체값.
 *
 * <p>상대가 느려지거나 죽으면 우리 스레드가 묶여 같이 느려지고, 결국 상세 페이지 전체가 죽는다(장애 전파).
 * 타임아웃으로 기다림을 자르고, 계속 실패하면 서킷을 열어 아예 부르지 않고 바로 대체값을 낸다.
 * 상대 서비스도 회복할 시간을 얻는다.</p>
 *
 * @param <T> 응답 본문 타입
 */
public class GuardedClient<T> {

	private static final Logger log = LoggerFactory.getLogger(GuardedClient.class);

	private final String name;

	private final RestClient restClient;

	private final CircuitBreaker breaker;

	private final String uriTemplate;

	private final Class<T> type;

	/** 마지막 정상값. null 이면 실패 시 옛 값을 보여 주지 않는다(가격처럼 틀리면 안 되는 값). */
	private final Cache lastGood;

	public GuardedClient(String name, RestClient restClient, CircuitBreaker breaker, String uriTemplate, Class<T> type,
			Cache lastGood) {
		this.name = name;
		this.restClient = restClient;
		this.breaker = breaker;
		this.uriTemplate = uriTemplate;
		this.type = type;
		this.lastGood = lastGood;
	}

	public Section<T> fetch(long resourceId) {
		try {
			T body = breaker.executeSupplier(() -> restClient.get().uri(uriTemplate, resourceId).retrieve().body(type));
			remember(resourceId, body);
			return Section.ok(body);
		}
		catch (CallNotPermittedException e) {
			return fallback(resourceId, "CIRCUIT_OPEN");
		}
		catch (HttpClientErrorException.NotFound e) {
			return Section.unavailable("NOT_FOUND");
		}
		catch (RuntimeException e) {
			String reason = reasonOf(e);
			log.warn("{} 호출 실패 resourceId={} reason={} cause={}", name, resourceId, reason, e.toString());
			return fallback(resourceId, reason);
		}
	}

	public CircuitBreaker.State state() {
		return breaker.getState();
	}

	private Section<T> fallback(long resourceId, String reason) {
		T stale = recall(resourceId);
		return stale == null ? Section.unavailable(reason) : Section.stale(stale, reason);
	}

	// 캐시(Redis)가 죽어도 외부 호출 결과를 버리지 않게, 캐시 오류는 기록만 하고 넘어간다
	private void remember(long resourceId, T body) {
		if (lastGood == null || body == null) {
			return;
		}
		try {
			lastGood.put(resourceId, body);
		}
		catch (RuntimeException e) {
			log.warn("{} 마지막 정상값 저장 실패: {}", name, e.toString());
		}
	}

	private T recall(long resourceId) {
		if (lastGood == null) {
			return null;
		}
		try {
			return lastGood.get(resourceId, type);
		}
		catch (RuntimeException e) {
			log.warn("{} 마지막 정상값 조회 실패: {}", name, e.toString());
			return null;
		}
	}

	private static String reasonOf(RuntimeException e) {
		if (e instanceof HttpServerErrorException) {
			return "SERVER_ERROR";
		}
		if (e instanceof HttpClientErrorException) {
			return "CLIENT_ERROR";
		}
		if (e instanceof ResourceAccessException) {
			for (Throwable cause = e; cause != null; cause = cause.getCause()) {
				if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
					return "TIMEOUT";
				}
			}
			return "CONNECTION_FAILED";
		}
		return "ERROR";
	}

}
