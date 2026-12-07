package io.github.kosugyeong.reservation.application;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.kosugyeong.reservation.domain.CapacityExceededException;
import io.github.kosugyeong.reservation.domain.Reservation;
import io.github.kosugyeong.reservation.persistence.ReservationRepository;

/**
 * 예약의 입구. 전략에 맞는 격리 수준으로 트랜잭션을 열고, 다시 하면 성공할 수 있는 실패만 재시도한다.
 *
 * <p>재시도는 반드시 트랜잭션 "바깥"에서 한다. 데드락으로 되돌려진 트랜잭션은 이미 끝났으므로
 * 그 안에서 다시 시도할 수 없고, 매 시도마다 새 트랜잭션을 열어야 한다.</p>
 */
@Service
public class ReservationService {

	private static final int MAX_BACKOFF_SHIFT = 6;

	private final ReservationWriter writer;

	private final ReservationRepository reservations;

	private final ReservationMetrics metrics;

	private final ReservationProperties.Retry retry;

	private final TransactionTemplate readCommitted;

	private final TransactionTemplate serializable;

	private final ApplicationEventPublisher events;

	ReservationService(ReservationWriter writer, ReservationRepository reservations, ReservationMetrics metrics,
			ReservationProperties properties, PlatformTransactionManager transactionManager,
			ApplicationEventPublisher events) {
		this.writer = writer;
		this.reservations = reservations;
		this.metrics = metrics;
		this.events = events;
		this.retry = properties.retry();
		this.readCommitted = template(transactionManager, TransactionDefinition.ISOLATION_READ_COMMITTED);
		this.serializable = template(transactionManager, TransactionDefinition.ISOLATION_SERIALIZABLE);
	}

	public ReservationView reserve(ReserveCommand command, LockStrategy strategy) {
		TransactionTemplate transaction = strategy == LockStrategy.SERIALIZABLE ? serializable : readCommitted;
		for (int attempt = 1;; attempt++) {
			try {
				ReservationView created = transaction.execute(status -> writer.write(command, strategy));
				metrics.outcome(strategy, "success");
				// 트랜잭션 바깥(커밋 뒤)에서 알린다. 롤백된 예약 때문에 캐시를 지우는 일이 없다
				events.publishEvent(ReservationChangedEvent.of(created));
				return created;
			}
			catch (CapacityExceededException e) {
				metrics.outcome(strategy, "capacity_exceeded");
				throw e;
			}
			catch (RuntimeException e) {
				Optional<TransientFailure> failure = TransientFailure.classify(e);
				if (failure.isEmpty()) {
					throw e;
				}
				metrics.transientFailure(strategy, failure.get());
				if (attempt >= retry.maxAttempts()) {
					metrics.outcome(strategy, "gave_up");
					throw new LockConflictException(failure.get(), attempt, e);
				}
				backoff(attempt);
			}
		}
	}

	public ReservationView get(long id) {
		return readCommitted.execute(status -> ReservationView.from(find(id)));
	}

	/** 취소는 자원 락을 잡지 않는다. 용량을 늘리는 방향이라 동시에 일어나도 규칙이 깨지지 않는다. */
	public void cancel(long id) {
		ReservationView cancelled = readCommitted.execute(status -> {
			Reservation reservation = find(id);
			reservation.cancel();
			return ReservationView.from(reservation);
		});
		events.publishEvent(ReservationChangedEvent.of(cancelled));
	}

	private Reservation find(long id) {
		return reservations.findById(id).orElseThrow(() -> new NotFoundException("예약을 찾을 수 없습니다: " + id));
	}

	/** 지수 백오프 + 지터: 같이 실패한 요청들이 같은 순간에 다시 부딪히지 않게 흩는다. */
	private void backoff(int attempt) {
		long base = retry.baseBackoff().toMillis() << Math.min(attempt - 1, MAX_BACKOFF_SHIFT); // 상한: 기본값의 64배
		long jitter = ThreadLocalRandom.current().nextLong(retry.baseBackoff().toMillis() + 1);
		try {
			Thread.sleep(Duration.ofMillis(base + jitter));
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("재시도 대기 중 인터럽트", e);
		}
	}

	private static TransactionTemplate template(PlatformTransactionManager manager, int isolation) {
		TransactionTemplate template = new TransactionTemplate(manager);
		template.setIsolationLevel(isolation);
		return template;
	}

}
