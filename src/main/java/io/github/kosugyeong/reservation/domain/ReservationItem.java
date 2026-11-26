package io.github.kosugyeong.reservation.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** 예약이 자원 하나에서 쓰는 양. 겹침 조회를 빠르게 하려고 예약 기간을 함께 저장한다. */
@Entity
@Table(name = "reservation_item")
public class ReservationItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "reservation_id", nullable = false)
	private Reservation reservation;

	// 자원 엔티티를 매번 읽을 필요가 없어 id 만 둔다
	@Column(name = "resource_id", nullable = false)
	private Long resourceId;

	@Column(nullable = false)
	private int units;

	@Column(name = "start_at", nullable = false)
	private Instant startAt;

	@Column(name = "end_at", nullable = false)
	private Instant endAt;

	protected ReservationItem() {
	}

	ReservationItem(Reservation reservation, long resourceId, int units, Instant startAt, Instant endAt) {
		if (units <= 0) {
			throw new IllegalArgumentException("units 는 1 이상이어야 합니다.");
		}
		this.reservation = reservation;
		this.resourceId = resourceId;
		this.units = units;
		this.startAt = startAt;
		this.endAt = endAt;
	}

	public Long getId() {
		return id;
	}

	public Long getResourceId() {
		return resourceId;
	}

	public int getUnits() {
		return units;
	}

}
