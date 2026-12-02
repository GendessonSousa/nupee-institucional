package br.edu.nupee.media;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

/**
 * Abstração de armazenamento de fotos desacoplada da infraestrutura física (local em dev).
 */
public interface PhotoStorageService {

	String storeTeamPhoto(byte[] content);

	StoredPhoto loadTeamPhoto(String filename);

	void deleteTeamPhoto(String filename);

	record StoredPhoto(
			Resource resource,
			MediaType mediaType,
			long contentLength,
			String filename) {
	}
}
