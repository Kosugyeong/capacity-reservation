package io.github.kosugyeong.reservation.application;

import java.sql.SQLException;
import java.util.Optional;

/** 같은 요청을 다시 하면 성공할 수 있는 DB 실패. PostgreSQL 의 SQLSTATE 로 구분한다. */
public enum TransientFailure {

	/** 40P01 — 데드락. DB 가 순환 대기를 찾아 한쪽 트랜잭션을 되돌렸다. */
	DEADLOCK("40P01"),

	/** 40001 — 직렬화 실패. SERIALIZABLE 에서 동시 실행 결과가 순서대로 실행한 것과 다를 수 있어 되돌렸다. */
	SERIALIZATION("40001"),

	/** 55P03 — 잠금을 바로 얻지 못함(lock_timeout · NOWAIT). */
	LOCK_NOT_AVAILABLE("55P03");

	private final String sqlState;

	TransientFailure(String sqlState) {
		this.sqlState = sqlState;
	}

	/**
	 * 예외의 원인 사슬에서 JDBC SQLException 을 찾아 SQLSTATE 로 판정한다.
	 * Hibernate · Spring 이 감싼 예외 종류는 버전마다 달라질 수 있지만 SQLSTATE 는 DB 가 정한 값이라 안정적이다.
	 */
	public static Optional<TransientFailure> classify(Throwable error) {
		for (Throwable cause = error; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sql) {
				for (TransientFailure failure : values()) {
					if (failure.sqlState.equals(sql.getSQLState())) {
						return Optional.of(failure);
					}
				}
			}
			if (cause.getCause() == cause) {
				break;
			}
		}
		return Optional.empty();
	}

}
