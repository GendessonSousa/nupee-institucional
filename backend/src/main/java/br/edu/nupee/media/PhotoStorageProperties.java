package br.edu.nupee.media;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "nupee.storage.photos")
public record PhotoStorageProperties(
		@NotBlank String teamDir,
		@Min(1) long maxFileSizeBytes,
		@Min(1) int maxSourceWidth,
		@Min(1) int maxSourceHeight,
		@Min(1) long maxSourcePixels,
		@Min(1) int maxOutputDimension,
		@DecimalMin("0.1") @DecimalMax("1.0") float jpegQuality) {
}
