package io.github.kosugyeong.reservation.application;

/** 동시에 들어온 예약끼리 용량 규칙을 지키는 방법. 비교 실험을 위해 요청마다 고를 수 있다. */
public enum LockStrategy {

	/** 잠그지 않는다. 확인과 쓰기 사이 틈 때문에 초과 예약(Write Skew)이 생긴다. 비교용. */
	NONE,

	/** 자원 행을 id 순서로 한 번에 잠근 뒤 확인하고 쓴다. 기본값. */
	SORTED,

	/** 요청에 적힌 순서대로 하나씩 잠근다. 반대 순서로 잡는 요청끼리 데드락이 난다. 비교용. */
	UNSORTED,

	/** 잠그지 않고 SERIALIZABLE 격리에 맡긴다. 충돌하면 DB 가 직렬화 실패로 한쪽을 되돌린다. */
	SERIALIZABLE

}
