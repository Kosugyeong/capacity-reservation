package io.github.kosugyeong.reservation.persistence;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.kosugyeong.reservation.domain.Interval;
import io.github.kosugyeong.reservation.domain.ReservationItem;
import io.github.kosugyeong.reservation.domain.ReservationStatus;

public interface ReservationItemRepository extends JpaRepository<ReservationItem, Long> {

	/**
	 * 이 자원에서 [startAt, endAt) 과 겹치는 살아 있는 예약.
	 * 두 반열린 구간은 "내 시작 < 상대 끝 AND 내 끝 > 상대 시작" 일 때 겹친다.
	 */
	@Query("""
			select new io.github.kosugyeong.reservation.domain.Interval(i.startAt, i.endAt, i.units)
			  from ReservationItem i
			 where i.resourceId = :resourceId
			   and i.reservation.status = :status
			   and i.startAt < :endAt
			   and i.endAt > :startAt
			""")
	List<Interval> findOverlapping(@Param("resourceId") Long resourceId, @Param("status") ReservationStatus status,
			@Param("startAt") Instant startAt, @Param("endAt") Instant endAt);

}
