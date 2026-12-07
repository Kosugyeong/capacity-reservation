package io.github.kosugyeong.reservation.detail;

import java.io.Serializable;
import java.time.LocalDate;

/** 하루 동안 가장 붐빈 순간의 사용량과 남은 용량. Redis 에 저장하므로 직렬화할 수 있어야 한다. */
public record UsageSnapshot(LocalDate day, int capacity, int peak, int available) implements Serializable {

}
