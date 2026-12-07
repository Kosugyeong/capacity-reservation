package io.github.kosugyeong.reservation.detail;

public final class CacheNames {

	/** 자원 · 날짜별 사용 현황(화면 표시용). */
	public static final String USAGE = "resource-usage";

	/** 평점 서비스의 마지막 정상 응답. 평점 서비스가 죽었을 때 대신 보여 준다. */
	public static final String RATING_LAST_GOOD = "rating-last-good";

	private CacheNames() {
	}

}
