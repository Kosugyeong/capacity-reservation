package io.github.kosugyeong.reservation.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.kosugyeong.reservation.domain.Reservation;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

}
