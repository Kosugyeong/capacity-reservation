package io.github.kosugyeong.reservation.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

@Entity
@Table(name = "reservation")
public class Reservation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "start_at", nullable = false)
	private Instant startAt;

	@Column(name = "end_at", nullable = false)
	private Instant endAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReservationStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ReservationItem> items = new ArrayList<>();

	protected Reservation() {
	}

	private Reservation(Instant startAt, Instant endAt, ReservationStatus status) {
		if (!startAt.isBefore(endAt)) {
			throw new IllegalArgumentException("startAt 은 endAt 보다 앞이어야 합니다.");
		}
		this.startAt = startAt;
		this.endAt = endAt;
		this.status = status;
		this.createdAt = Instant.now();
	}

	public static Reservation confirmed(Instant startAt, Instant endAt) {
		return new Reservation(startAt, endAt, ReservationStatus.CONFIRMED);
	}

	public void addItem(long resourceId, int units) {
		items.add(new ReservationItem(this, resourceId, units, startAt, endAt));
	}

	/** 취소하면 겹침 계산에서 빠져 용량이 돌아온다. 이미 취소된 예약을 다시 취소해도 결과는 같다(멱등). */
	public void cancel() {
		this.status = ReservationStatus.CANCELLED;
	}

	public Long getId() {
		return id;
	}

	public Instant getStartAt() {
		return startAt;
	}

	public Instant getEndAt() {
		return endAt;
	}

	public ReservationStatus getStatus() {
		return status;
	}

	public List<ReservationItem> getItems() {
		return Collections.unmodifiableList(items);
	}

}
