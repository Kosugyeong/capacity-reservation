package io.github.kosugyeong.reservation.detail;

/**
 * 상세 화면의 칸 하나. 칸마다 따로 성공 · 실패해서, 한 칸이 망가져도 페이지 전체는 나간다.
 *
 * @param status OK(정상) · STALE(실패해서 마지막 정상값을 대신 보여 줌) · UNAVAILABLE(비움)
 * @param reason 정상이 아닐 때 이유. 화면 문구와 모니터링에 쓴다(TIMEOUT · CIRCUIT_OPEN · SERVER_ERROR …)
 */
public record Section<T>(Status status, T data, String reason) {

	public enum Status {
		OK, STALE, UNAVAILABLE
	}

	public static <T> Section<T> ok(T data) {
		return new Section<>(Status.OK, data, null);
	}

	public static <T> Section<T> stale(T data, String reason) {
		return new Section<>(Status.STALE, data, reason);
	}

	public static <T> Section<T> unavailable(String reason) {
		return new Section<>(Status.UNAVAILABLE, null, reason);
	}

}
