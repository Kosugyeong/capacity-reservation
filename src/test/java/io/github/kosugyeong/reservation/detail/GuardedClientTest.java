package io.github.kosugyeong.reservation.detail;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import io.github.kosugyeong.reservation.support.StubServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

/** 외부 서비스 하나를 진짜 HTTP 로 부르며 타임아웃 · 서킷 브레이커 · 대체값을 확인한다. */
class GuardedClientTest {

	private static final String OK_BODY = "{\"average\":4.5,\"count\":12}";

	private static final Duration READ_TIMEOUT = Duration.ofMillis(300);

	/** 최근 4번 중 50% 이상 실패하면 열림, 열린 뒤 300ms 지나면 1번 시험. */
	private static final ExternalProperties.Breaker BREAKER = new ExternalProperties.Breaker(50, 4, 4,
			Duration.ofMillis(300), 1);

	private StubServer server;

	private Cache lastGood;

	private CircuitBreaker breaker;

	private GuardedClient<Rating> client;

	@BeforeEach
	void setUp() throws Exception {
		server = StubServer.start();
		lastGood = new ConcurrentMapCache(CacheNames.RATING_LAST_GOOD);
		breaker = CircuitBreakers.create(CircuitBreakerRegistry.ofDefaults(), "rating", BREAKER);
		client = new GuardedClient<>("rating",
				DetailConfig.restClient(server.baseUrl(), Duration.ofMillis(200), READ_TIMEOUT), breaker,
				"/ratings/{id}", Rating.class, lastGood);
	}

	@AfterEach
	void tearDown() {
		server.close();
	}

	@Test
	void 정상_응답이면_OK이고_마지막_정상값으로_기억한다() {
		server.respond(200, OK_BODY);

		Section<Rating> section = client.fetch(1);

		assertThat(section.status()).isEqualTo(Section.Status.OK);
		assertThat(section.data().average()).isEqualTo(4.5);
		assertThat(lastGood.get(1L, Rating.class)).isEqualTo(new Rating(4.5, 12));
	}

	@Test
	void 응답이_읽기_타임아웃보다_늦으면_기다리지_않고_마지막_정상값을_STALE로_보여_준다() {
		server.respond(200, OK_BODY);
		client.fetch(1);
		server.delay(Duration.ofSeconds(3));

		long started = System.nanoTime();
		Section<Rating> section = client.fetch(1);
		long elapsedMs = Duration.ofNanos(System.nanoTime() - started).toMillis();

		assertThat(elapsedMs).isLessThan(1_500); // 3초를 다 기다리지 않는다
		assertThat(section.status()).isEqualTo(Section.Status.STALE);
		assertThat(section.reason()).isEqualTo("TIMEOUT");
		assertThat(section.data()).isEqualTo(new Rating(4.5, 12));
	}

	@Test
	void 마지막_정상값이_없으면_칸을_비운다() {
		server.respond(503, "{}");

		Section<Rating> section = client.fetch(2);

		assertThat(section.status()).isEqualTo(Section.Status.UNAVAILABLE);
		assertThat(section.reason()).isEqualTo("SERVER_ERROR");
	}

	@Test
	void 실패가_쌓이면_서킷이_열려_상대_서버를_더_부르지_않는다() {
		server.respond(503, "{}");
		for (int i = 0; i < 4; i++) {
			client.fetch(1);
		}
		assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
		int hitsWhenOpened = server.hits();

		for (int i = 0; i < 10; i++) {
			assertThat(client.fetch(1).reason()).isEqualTo("CIRCUIT_OPEN");
		}

		assertThat(server.hits()).isEqualTo(hitsWhenOpened); // 열린 동안은 한 번도 부르지 않았다(빠른 실패)
	}

	@Test
	void 열린_뒤_대기_시간이_지나면_한_번_시험하고_성공하면_닫힌다() throws Exception {
		server.respond(503, "{}");
		for (int i = 0; i < 4; i++) {
			client.fetch(1);
		}
		assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

		Thread.sleep(400); // waitInOpenState(300ms) 경과
		server.respond(200, OK_BODY); // 상대 서비스 회복

		assertThat(client.fetch(1).status()).isEqualTo(Section.Status.OK); // 반열림에서 시험한 1번이 성공
		assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
	}

	@Test
	void 없는_자원_404는_상대_서비스_고장이_아니라서_서킷_실패로_세지_않는다() {
		server.respond(404, "{}");

		for (int i = 0; i < 8; i++) {
			assertThat(client.fetch(99).reason()).isEqualTo("NOT_FOUND");
		}

		assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
		assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();
	}

}
