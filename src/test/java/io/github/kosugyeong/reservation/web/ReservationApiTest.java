package io.github.kosugyeong.reservation.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import io.github.kosugyeong.reservation.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReservationApiTest {

	private static final String NINE = "2030-01-01T09:00:00Z";

	private static final String TEN = "2030-01-01T10:00:00Z";

	@Autowired
	MockMvc mvc;

	@Test
	void 예약하고_용량을_넘으면_409_취소하면_용량이_돌아온다() throws Exception {
		long resourceId = createResource("회의실 A", 2);

		String created = mvc.perform(reserve(resourceId, 2))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("CONFIRMED"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		long reservationId = ((Number) JsonPath.read(created, "$.id")).longValue();

		mvc.perform(reserve(resourceId, 1))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CAPACITY_EXCEEDED"))
			.andExpect(jsonPath("$.available").value(0));

		mvc.perform(get("/api/resources/{id}/usage", resourceId).param("from", NINE).param("to", TEN))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.peak").value(2));

		mvc.perform(delete("/api/reservations/{id}", reservationId)).andExpect(status().isNoContent());

		mvc.perform(reserve(resourceId, 1)).andExpect(status().isCreated());
	}

	@Test
	void 잘못된_요청은_400_없는_자원은_404() throws Exception {
		long resourceId = createResource("회의실 B", 2);

		mvc.perform(post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content("""
				{"startAt":"%s","endAt":"%s","items":[{"resourceId":%d,"units":1}]}
				""".formatted(TEN, NINE, resourceId))).andExpect(status().isBadRequest());

		mvc.perform(reserve(resourceId, 0)).andExpect(status().isBadRequest());

		mvc.perform(reserve(Long.MAX_VALUE, 1))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	private long createResource(String name, int capacity) throws Exception {
		String body = mvc
			.perform(post("/api/resources").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"%s\",\"capacity\":%d}".formatted(name, capacity)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.id")).longValue();
	}

	private static org.springframework.test.web.servlet.RequestBuilder reserve(long resourceId, int units) {
		return post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content("""
				{"startAt":"%s","endAt":"%s","items":[{"resourceId":%d,"units":%d}]}
				""".formatted(NINE, TEN, resourceId, units));
	}

}
