package io.github.kosugyeong.reservation.detail;

/** 상세 화면 응답. 기본 정보는 꼭 있어야 하고, 나머지 칸은 각자 실패할 수 있다. */
public record ResourceDetail(long id, String name, int capacity, Section<UsageSnapshot> usage,
		Section<Rating> rating, Section<Price> price) {

}
