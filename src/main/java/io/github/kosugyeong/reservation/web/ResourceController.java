package io.github.kosugyeong.reservation.web;

import java.net.URI;
import java.time.Instant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.kosugyeong.reservation.application.NotFoundException;
import io.github.kosugyeong.reservation.application.UsageService;
import io.github.kosugyeong.reservation.resource.Resource;
import io.github.kosugyeong.reservation.resource.ResourceRepository;

@RestController
@RequestMapping("/api/resources")
class ResourceController {

	private final ResourceRepository resources;

	private final UsageService usage;

	ResourceController(ResourceRepository resources, UsageService usage) {
		this.resources = resources;
		this.usage = usage;
	}

	record CreateResourceRequest(@NotBlank @Size(max = 100) String name, @Positive int capacity) {
	}

	record ResourceResponse(Long id, String name, int capacity) {

		static ResourceResponse from(Resource resource) {
			return new ResourceResponse(resource.getId(), resource.getName(), resource.getCapacity());
		}

	}

	@PostMapping
	@Transactional
	ResponseEntity<ResourceResponse> create(@Valid @RequestBody CreateResourceRequest request) {
		Resource saved = resources.save(new Resource(request.name(), request.capacity()));
		return ResponseEntity.created(URI.create("/api/resources/" + saved.getId())).body(ResourceResponse.from(saved));
	}

	@GetMapping("/{id}")
	ResourceResponse get(@PathVariable long id) {
		return resources.findById(id)
			.map(ResourceResponse::from)
			.orElseThrow(() -> new NotFoundException("자원을 찾을 수 없습니다: " + id));
	}

	/** 기간 안 최대 사용량과 남은 용량. */
	@GetMapping("/{id}/usage")
	UsageService.Usage usage(@PathVariable long id, @RequestParam Instant from, @RequestParam Instant to) {
		return usage.peak(id, from, to);
	}

}
