package io.github.kosugyeong.reservation.detail;

/** 가격 서비스 응답. 시간당 요금. */
public record Price(long hourlyPrice, String currency) {

}
