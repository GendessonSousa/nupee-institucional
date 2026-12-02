package br.edu.nupee.media;

import br.edu.nupee.media.PhotoStorageService.StoredPhoto;
import java.time.Duration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Entrega pública segura de fotos armazenadas da equipe.
 */
@RestController
@RequestMapping("/api/public/media")
public class PublicMediaController {

	private final PhotoStorageService photoStorageService;

	public PublicMediaController(PhotoStorageService photoStorageService) {
		this.photoStorageService = photoStorageService;
	}

	@GetMapping("/team/{filename}")
	public ResponseEntity<Resource> getTeamPhoto(@PathVariable String filename) {
		StoredPhoto photo = photoStorageService.loadTeamPhoto(filename);
		return ResponseEntity.ok()
				.contentType(photo.mediaType())
				.contentLength(photo.contentLength())
				.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
				.header("X-Content-Type-Options", "nosniff")
				.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + photo.filename() + "\"")
				.body(photo.resource());
	}
}
