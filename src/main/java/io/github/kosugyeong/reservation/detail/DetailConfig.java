package io.github.kosugyeong.reservation.detail;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

@Configuration(proxyBeanMethods = false)
@EnableCaching
class DetailConfig implements CachingConfigurer {

	/**
	 * 캐시(Redis) 읽기 · 쓰기가 실패하면 예외를 던지지 않고 기록만 한다.
	 * 그러면 {@code @Cacheable} 메서드가 그냥 실행돼 DB 에서 읽는다 — 캐시 장애가 화면 장애가 되지 않는다.
	 */
	@Override
	public CacheErrorHandler errorHandler() {
		return new LoggingCacheErrorHandler();
	}

	@Bean
	RedisCacheManagerBuilderCustomizer cacheTtls(DetailProperties properties) {
		return builder -> builder
			.withCacheConfiguration(CacheNames.USAGE,
					RedisCacheConfiguration.defaultCacheConfig().entryTtl(properties.usageTtl()))
			.withCacheConfiguration(CacheNames.RATING_LAST_GOOD,
					RedisCacheConfiguration.defaultCacheConfig().entryTtl(properties.ratingLastGoodTtl()));
	}

	@Bean
	CircuitBreakerRegistry circuitBreakerRegistry() {
		return CircuitBreakerRegistry.ofDefaults();
	}

	@Bean
	GuardedClient<Rating> ratingClient(ExternalProperties external, CircuitBreakerRegistry registry,
			CacheManager cacheManager) {
		ExternalProperties.Service rating = external.rating();
		return new GuardedClient<>("rating", restClient(rating),
				CircuitBreakers.create(registry, "rating", rating.circuitBreaker()), "/ratings/{id}", Rating.class,
				cacheManager.getCache(CacheNames.RATING_LAST_GOOD));
	}

	/** 가격은 옛 값을 보여 주면 잘못된 가격으로 결제될 수 있어 마지막 정상값을 쓰지 않는다. */
	@Bean
	GuardedClient<Price> pricingClient(ExternalProperties external, CircuitBreakerRegistry registry) {
		ExternalProperties.Service pricing = external.pricing();
		return new GuardedClient<>("pricing", restClient(pricing),
				CircuitBreakers.create(registry, "pricing", pricing.circuitBreaker()), "/prices/{id}", Price.class,
				null);
	}

	/** 외부 호출은 대부분 기다리는 시간이라 가상 스레드로 칸마다 하나씩 띄운다. */
	@Bean(destroyMethod = "close")
	ExecutorService detailExecutor() {
		return Executors.newVirtualThreadPerTaskExecutor();
	}

	static RestClient restClient(ExternalProperties.Service service) {
		return restClient(service.baseUrl(), service.connectTimeout(), service.readTimeout());
	}

	static RestClient restClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
		HttpClient http = HttpClient.newBuilder()
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(connectTimeout)
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(http);
		requestFactory.setReadTimeout(readTimeout);
		return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
	}

}
