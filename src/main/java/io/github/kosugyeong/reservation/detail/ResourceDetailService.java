package io.github.kosugyeong.reservation.detail;

import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import io.github.kosugyeong.reservation.application.NotFoundException;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;

/**
 * 상세 화면을 조립한다. 상품 상세 페이지처럼 여러 출처의 데이터를 한 화면에 모은다.
 *
 * <ul>
 * <li>기본 정보(DB)는 필수: 없으면 404.</li>
 * <li>나머지 칸(사용 현황 · 평점 · 가격)은 동시에 부르고, 각자 실패해도 그 칸만 비운다.</li>
 * <li>페이지 전체에 시간 예산을 둔다. 어느 칸이 멈춰도 예산이 지나면 기다리지 않고 응답한다.</li>
 * </ul>
 */
@Service
public class ResourceDetailService {

	private static final Logger log = LoggerFactory.getLogger(ResourceDetailService.class);

	private final ResourceRepository resources;

	private final UsageSnapshotService usage;

	private final GuardedClient<Rating> rating;

	private final GuardedClient<Price> pricing;

	private final Executor executor;

	private final Duration pageBudget;

	public ResourceDetailService(ResourceRepository resources, UsageSnapshotService usage,
			@Qualifier("ratingClient") GuardedClient<Rating> rating,
			@Qualifier("pricingClient") GuardedClient<Price> pricing, @Qualifier("detailExecutor") Executor executor,
			DetailProperties properties) {
		this.resources = resources;
		this.usage = usage;
		this.rating = rating;
		this.pricing = pricing;
		this.executor = executor;
		this.pageBudget = properties.pageBudget();
	}

	public ResourceDetail get(long resourceId, LocalDate day) {
		long deadline = System.nanoTime() + pageBudget.toNanos();
		Resource resource = resources.findById(resourceId)
			.orElseThrow(() -> new NotFoundException("자원을 찾을 수 없습니다: " + resourceId));

		// 칸끼리 서로 기다리지 않게 동시에 출발시킨다. 총 시간 ≈ 가장 느린 칸(최대 예산)
		CompletableFuture<Section<UsageSnapshot>> usageSection = start(
				() -> Section.ok(usage.daily(resourceId, day)));
		CompletableFuture<Section<Rating>> ratingSection = start(() -> rating.fetch(resourceId));
		CompletableFuture<Section<Price>> priceSection = start(() -> pricing.fetch(resourceId));

		return new ResourceDetail(resourceId, resource.getName(), resource.getCapacity(),
				await(usageSection, deadline, "usage"), await(ratingSection, deadline, "rating"),
				await(priceSection, deadline, "price"));
	}

	private <T> CompletableFuture<Section<T>> start(Supplier<Section<T>> section) {
		return CompletableFuture.supplyAsync(section, executor);
	}

	/** 남은 예산만큼만 기다린다. 넘기면 그 칸을 비우고 작업은 중단을 요청한다. */
	private <T> Section<T> await(CompletableFuture<Section<T>> section, long deadline, String name) {
		long remaining = Math.max(0, deadline - System.nanoTime());
		try {
			return section.get(remaining, TimeUnit.NANOSECONDS);
		}
		catch (TimeoutException e) {
			section.cancel(true);
			log.warn("상세 화면 {} 칸이 예산 {}ms 안에 오지 않아 비움", name, pageBudget.toMillis());
			return Section.unavailable("PAGE_BUDGET_EXCEEDED");
		}
		catch (ExecutionException e) {
			log.warn("상세 화면 {} 칸 실패: {}", name, e.getCause().toString());
			return Section.unavailable("ERROR");
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return Section.unavailable("INTERRUPTED");
		}
	}

}
