package io.github.kosugyeong.reservation.detail;

import java.io.Serializable;

/** 평점 서비스 응답. 마지막 정상값으로 캐시에 넣으므로 직렬화할 수 있어야 한다. */
public record Rating(double average, int count) implements Serializable {

}
