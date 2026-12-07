package io.github.kosugyeong.reservation.detail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import io.github.kosugyeong.reservation.application.NotFoundException;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;
import io.github.kosugyeong.reservation.support.StubServer;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

/**
 * 상세 화면 조립: 의존 하나가 망가져도 나머지 칸은 채워 응답하는지, 멈춰도 예산 안에 응답하는지.
 * DB 와 캐시는 가짜로 바꾸고, 외부 서비스는 진짜 HTTP 서버로 흉내 낸다.
 */
class ResourceDetailServiceTest {

	private static final LocalDate DAY = LocalDate.of(2030, 1, 1);

	private static final UsageSnapshot USAGE = new UsageSnapshot(DAY, 10, 4, 6);

	private static final ExternalProperties.Breaker BREAKER = new ExternalProperties.Breaker(50, 10, 5,
			Duration.ofSeconds(10), 2);

	private StubServer ratingServer;

	private StubServer pricingServer;

	private ResourceRepository resources;

	private UsageSnapshotService usage;

	private ExecutorService executor;

	@BeforeEach
	void setUp() throws Exception {
		ratingServer = StubServer.start().respond(200, "{\"average\":4.2,\"count\":30}");
		pricingServer = StubServer.start().respond(200, "{\"hourlyPrice\":15000,\"currency\":\"KRW\"}");
		resources = mock(ResourceRepository.class);
		usage = mock(UsageSnapshotService.class);
		when(resources.findById(7L)).thenReturn(Optional.of(new Resource("회의실 A", 10)));
		when(usage.daily(anyLong(), any())).thenReturn(USAGE);
		executor = Executors.newVirtualThreadPerTaskExecutor();
	}

	@AfterEach
	void tearDown() {
		ratingServer.close();
		pricingServer.close();
		executor.close();
	}

	@Test
	void 모든_의존이_정상이면_모든_칸이_OK() {
		ResourceDetail detail = service(Duration.ofMillis(300), Duration.ofMillis(800)).get(7, DAY);

		assertThat(detail.name()).isEqualTo("회의실 A");
		assertThat(detail.usage().data()).isEqualTo(USAGE);
		assertThat(detail.rating().data()).isEqualTo(new Rating(4.2, 30));
		assertThat(detail.price().data()).isEqualTo(new Price(15000, "KRW"));
	}

	@Test
	void 평점_서비스가_죽어도_나머지_칸은_채워서_응답한다() {
		ratingServer.respond(503, "{}");

		ResourceDetail detail = service(Duration.ofMillis(300), Duration.ofMillis(800)).get(7, DAY);

		assertThat(detail.rating().status()).isEqualTo(Section.Status.UNAVAILABLE);
		assertThat(detail.price().status()).isEqualTo(Section.Status.OK);
		assertThat(detail.usage().status()).isEqualTo(Section.Status.OK);
	}

	@Test
	void 의존_서비스가_멈춰도_페이지_예산_안에_응답한다() {
		// 읽기 타임아웃을 일부러 길게(5초) 잡아도, 페이지 예산(300ms)이 전체 대기 시간을 자른다
		ratingServer.delay(Duration.ofSeconds(3));
		ResourceDetailService service = service(Duration.ofSeconds(5), Duration.ofMillis(300));

		long started = System.nanoTime();
		ResourceDetail detail = service.get(7, DAY);
		long elapsedMs = Duration.ofNanos(System.nanoTime() - started).toMillis();

		assertThat(elapsedMs).isLessThan(1_500);
		assertThat(detail.rating().status()).isEqualTo(Section.Status.UNAVAILABLE);
		assertThat(detail.rating().reason()).isEqualTo("PAGE_BUDGET_EXCEEDED");
		assertThat(detail.price().status()).isEqualTo(Section.Status.OK);
	}

	@Test
	void 사용_현황_조회가_실패해도_페이지는_깨지지_않는다() {
		when(usage.daily(anyLong(), any())).thenThrow(new IllegalStateException("DB 일시 장애"));

		ResourceDetail detail = service(Duration.ofMillis(300), Duration.ofMillis(800)).get(7, DAY);

		assertThat(detail.usage().status()).isEqualTo(Section.Status.UNAVAILABLE);
		assertThat(detail.rating().status()).isEqualTo(Section.Status.OK);
	}

	@Test
	void 자원이_없으면_페이지_자체가_없다() {
		ResourceDetailService service = service(Duration.ofMillis(300), Duration.ofMillis(800));

		assertThatThrownBy(() -> service.get(404, DAY)).isInstanceOf(NotFoundException.class);
	}

	private ResourceDetailService service(Duration readTimeout, Duration pageBudget) {
		CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
		GuardedClient<Rating> rating = new GuardedClient<>("rating",
				DetailConfig.restClient(ratingServer.baseUrl(), Duration.ofMillis(200), readTimeout),
				CircuitBreakers.create(registry, "rating", BREAKER), "/ratings/{id}", Rating.class,
				new ConcurrentMapCache(CacheNames.RATING_LAST_GOOD));
		GuardedClient<Price> pricing = new GuardedClient<>("pricing",
				DetailConfig.restClient(pricingServer.baseUrl(), Duration.ofMillis(200), readTimeout),
				CircuitBreakers.create(registry, "pricing", BREAKER), "/prices/{id}", Price.class, null);
		DetailProperties properties = new DetailProperties("Asia/Seoul", pageBudget, Duration.ofSeconds(30),
				Duration.ofHours(1));
		return new ResourceDetailService(resources, usage, rating, pricing, executor, properties);
	}

}
