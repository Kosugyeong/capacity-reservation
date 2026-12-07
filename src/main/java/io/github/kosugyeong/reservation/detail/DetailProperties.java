package io.github.kosugyeong.reservation.detail;

import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("detail")
public record DetailProperties(@DefaultValue("Asia/Seoul") String zone, @DefaultValue("800ms") Duration pageBudget,
		@DefaultValue("30s") Duration usageTtl, @DefaultValue("1h") Duration ratingLastGoodTtl) {

	public ZoneId zoneId() {
		return ZoneId.of(zone);
	}

}
