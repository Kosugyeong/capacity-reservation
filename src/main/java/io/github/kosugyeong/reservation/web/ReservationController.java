package io.github.kosugyeong.reservation.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.kosugyeong.reservation.application.LockStrategy;
import io.github.kosugyeong.reservation.application.ReservationService;
import io.github.kosugyeong.reservation.application.ReservationView;
import io.github.kosugyeong.reservation.application.ReserveCommand;

@RestController
@RequestMapping("/api/reservations")
class ReservationController {

	private final ReservationService reservations;

	ReservationController(ReservationService reservations) {
		this.reservations = reservations;
	}

	record ItemRequest(@NotNull Long resourceId, @Positive int units) {
	}

	record ReserveRequest(@NotNull Instant startAt, @NotNull Instant endAt, @NotEmpty List<@Valid ItemRequest> items) {

		ReserveCommand toCommand() {
			return new ReserveCommand(startAt, endAt,
					items.stream().map(i -> new ReserveCommand.Item(i.resourceId(), i.units())).toList());
		}

	}

	/** strategy 는 비교 실험용. 지정하지 않으면 정렬 잠금(SORTED). */
	@PostMapping
	ResponseEntity<ReservationView> reserve(@Valid @RequestBody ReserveRequest request,
			@RequestParam(defaultValue = "SORTED") LockStrategy strategy) {
		ReservationView created = reservations.reserve(request.toCommand(), strategy);
		return ResponseEntity.created(URI.create("/api/reservations/" + created.id())).body(created);
	}

	@GetMapping("/{id}")
	ReservationView get(@PathVariable long id) {
		return reservations.get(id);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> cancel(@PathVariable long id) {
		reservations.cancel(id);
		return ResponseEntity.noContent().build();
	}

}
