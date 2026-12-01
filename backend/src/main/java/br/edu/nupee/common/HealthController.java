package br.edu.nupee.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Basic infrastructure health endpoint to verify the Spring Web application is running.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

	@GetMapping
	public Map<String, String> health() {
		return Map.of("status", "UP", "service", "nupee-backend");
	}
}
