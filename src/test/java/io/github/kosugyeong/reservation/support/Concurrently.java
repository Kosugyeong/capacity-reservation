package io.github.kosugyeong.reservation.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

/** n 개의 작업을 모두 준비시킨 뒤 같은 순간에 출발시킨다. 성공과 실패를 모두 결과로 돌려준다. */
public final class Concurrently {

	private Concurrently() {
	}

	public record Outcome<T>(T value, Throwable error) {

		public boolean succeeded() {
			return error == null;
		}

	}

	public static <T> List<Outcome<T>> run(int n, IntFunction<Callable<T>> taskFactory) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(n);
		CountDownLatch ready = new CountDownLatch(n);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Outcome<T>>> futures = new ArrayList<>();
		try {
			for (int i = 0; i < n; i++) {
				Callable<T> task = taskFactory.apply(i);
				futures.add(pool.submit(() -> {
					ready.countDown();
					start.await();
					try {
						return new Outcome<>(task.call(), null);
					}
					catch (Throwable error) {
						return new Outcome<T>(null, error);
					}
				}));
			}
			ready.await();
			start.countDown();
			List<Outcome<T>> outcomes = new ArrayList<>();
			for (Future<Outcome<T>> future : futures) {
				outcomes.add(future.get(60, TimeUnit.SECONDS));
			}
			return outcomes;
		}
		finally {
			pool.shutdownNow();
		}
	}

}
