package io.github.kosugyeong.reservation.resource;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResourceRepository extends JpaRepository<Resource, Long> {

	/**
	 * 자원 행을 id 순서로 한 번에 잠근다.
	 * 모든 요청이 같은 순서로 잠그므로 순환 대기(데드락)가 생기지 않는다.
	 * PostgreSQL 은 정렬한 뒤 행을 잠그므로 잠그는 순서도 id 순서다.
	 */
	@Query(value = "SELECT id FROM resource WHERE id IN (:ids) ORDER BY id FOR UPDATE", nativeQuery = true)
	List<Long> lockAllInIdOrder(@Param("ids") Collection<Long> ids);

	/** 자원 행 하나를 잠근다. 여러 번 부르면 부르는 순서대로 잠긴다(UNSORTED 비교용). */
	@Query(value = "SELECT id FROM resource WHERE id = :id FOR UPDATE", nativeQuery = true)
	Optional<Long> lockOne(@Param("id") Long id);

}
