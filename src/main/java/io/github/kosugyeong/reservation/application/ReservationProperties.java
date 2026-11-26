package io.github.kosugyeong.reservation.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("reservation")
public record ReservationProperties(@DefaultValue Retry retry, @DefaultValue Demo demo) {

	/** 데드락 · 직렬화 실패처럼 다시 하면 성공할 수 있는 실패만 재시도한다. */
	public record Retry(@DefaultValue("3") int maxAttempts, @DefaultValue("20ms") Duration baseBackoff) {

		public Retry {
			if (maxAttempts < 1) {
				throw new IllegalArgumentException("reservation.retry.max-attempts 는 1 이상이어야 합니다.");
			}
		}

	}

	/** 경쟁 상황을 테스트에서 확실히 재현하려고 넣는 인위적 지연. 운영에서는 0. */
	public record Demo(@DefaultValue("0ms") Duration checkToWriteDelay, @DefaultValue("0ms") Duration betweenLocksDelay) {

	}

}
