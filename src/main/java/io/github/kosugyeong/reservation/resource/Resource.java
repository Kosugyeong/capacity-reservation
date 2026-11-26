package io.github.kosugyeong.reservation.resource;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 예약할 수 있는 자원(회의실 · 장비 등). 같은 시각에 capacity 단위까지 나눠 쓸 수 있다. */
@Entity
@Table(name = "resource")
public class Resource {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(nullable = false)
	private int capacity;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected Resource() {
	}

	public Resource(String name, int capacity) {
		if (capacity <= 0) {
			throw new IllegalArgumentException("capacity 는 1 이상이어야 합니다.");
		}
		this.name = name;
		this.capacity = capacity;
		this.createdAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public int getCapacity() {
		return capacity;
	}

}
