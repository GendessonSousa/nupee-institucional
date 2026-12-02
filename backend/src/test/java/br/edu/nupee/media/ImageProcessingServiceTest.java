package br.edu.nupee.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.edu.nupee.common.exception.BusinessValidationException;
import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.xmp.XmpDirectory;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class ImageProcessingServiceTest {

	private ImageProcessingService service;

	@BeforeEach
	void setUp() {
		PhotoStorageProperties properties = new PhotoStorageProperties(
				"uploads/team",
				2_097_152L,
				6000,
				6000,
				25_000_000L,
				512,
				0.85f);
		service = new ImageProcessingService(properties);
	}

	@Test
	void shouldConvertJpegPngWithTransparencyAndWebpToCanonicalJpeg() throws Exception {
		byte[] jpegBytes = TestImageFixtures.createJpeg(800, 400, Color.BLUE, Color.RED);
		byte[] pngTransparentBytes = TestImageFixtures.createSolidPng(400, 300, new Color(0, 0, 0, 0), true);
		byte[] webpBytes = TestImageFixtures.createSolidVp8lWebp(120, 80, 20, 140, 220, 255);

		byte[] processedJpeg = service.processToCanonicalJpeg(jpegBytes);
		assertIsJpeg(processedJpeg);
		BufferedImage decodedJpeg = ImageIO.read(new ByteArrayInputStream(processedJpeg));
		assertThat(decodedJpeg.getWidth()).isEqualTo(512);
		assertThat(decodedJpeg.getHeight()).isEqualTo(256);

		byte[] processedPng = service.processToCanonicalJpeg(pngTransparentBytes);
		assertIsJpeg(processedPng);
		BufferedImage decodedPng = ImageIO.read(new ByteArrayInputStream(processedPng));
		assertThat(decodedPng.getWidth()).isEqualTo(400);
		assertThat(decodedPng.getHeight()).isEqualTo(300);
		Color pixel = new Color(decodedPng.getRGB(200, 150));
		assertThat(pixel.getRed()).isGreaterThan(245);
		assertThat(pixel.getGreen()).isGreaterThan(245);
		assertThat(pixel.getBlue()).isGreaterThan(245);

		byte[] processedWebp = service.processToCanonicalJpeg(webpBytes);
		assertIsJpeg(processedWebp);
		BufferedImage decodedWebp = ImageIO.read(new ByteArrayInputStream(processedWebp));
		assertThat(decodedWebp.getWidth()).isEqualTo(120);
		assertThat(decodedWebp.getHeight()).isEqualTo(80);
	}

	@Test
	void shouldApplyExifOrientationAndStripAllExifMetadata() throws Exception {
		// Imagem original 120x60: metade esquerda vermelha, metade direita azul.
		// Com Orientation 6 (90° CW), vira 60x120 com vermelho no topo e azul na base.
		byte[] exifJpeg = TestImageFixtures.createJpegWithExifOrientation(
				120,
				60,
				Color.RED,
				Color.BLUE,
				6);

		Metadata inputMeta = ImageMetadataReader.readMetadata(new ByteArrayInputStream(exifJpeg));
		assertThat(inputMeta.getFirstDirectoryOfType(ExifIFD0Directory.class)).isNotNull();

		byte[] processed = service.processToCanonicalJpeg(exifJpeg);
		assertIsJpeg(processed);

		BufferedImage outputImage = ImageIO.read(new ByteArrayInputStream(processed));
		assertThat(outputImage.getWidth()).isEqualTo(60);
		assertThat(outputImage.getHeight()).isEqualTo(120);

		Color topPixel = new Color(outputImage.getRGB(30, 15));
		Color bottomPixel = new Color(outputImage.getRGB(30, 105));
		assertThat(topPixel.getRed()).isGreaterThan(200);
		assertThat(topPixel.getBlue()).isLessThan(60);
		assertThat(bottomPixel.getBlue()).isGreaterThan(200);
		assertThat(bottomPixel.getRed()).isLessThan(60);

		Metadata outputMeta = ImageMetadataReader.readMetadata(new ByteArrayInputStream(processed));
		assertThat(outputMeta.getFirstDirectoryOfType(ExifIFD0Directory.class)).isNull();
		assertThat(outputMeta.getFirstDirectoryOfType(XmpDirectory.class)).isNull();
	}

	@Test
	void shouldRejectInvalidCorruptedOversizedAndPixelBombInputs() {
		assertThatThrownBy(() -> service.processToCanonicalJpeg(new byte[0]))
				.isInstanceOf(BusinessValidationException.class);

		byte[] disguisedHtml = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
		assertThatThrownBy(() -> service.processToCanonicalJpeg(disguisedHtml))
				.isInstanceOf(BusinessValidationException.class);

		byte[] corruptedJpegHeader = new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x01 };
		assertThatThrownBy(() -> service.processToCanonicalJpeg(corruptedJpegHeader))
				.isInstanceOf(BusinessValidationException.class);

		byte[] tooManyBytes = new byte[2_097_153];
		assertThatThrownBy(() -> service.processToCanonicalJpeg(tooManyBytes))
				.isInstanceOf(MaxUploadSizeExceededException.class);

		// 6000x5000 = 30.000.000 pixels > 25.000.000 (mesmo respeitando 6000x6000 individualmente)
		byte[] pixelBombWebp = TestImageFixtures.createSolidVp8lWebp(6000, 5000, 10, 20, 30, 255);
		assertThatThrownBy(() -> service.processToCanonicalJpeg(pixelBombWebp))
				.isInstanceOf(BusinessValidationException.class)
				.hasMessageContaining("pixels");

		byte[] oversizedDimensionWebp = TestImageFixtures.createSolidVp8lWebp(6001, 100, 10, 20, 30, 255);
		assertThatThrownBy(() -> service.processToCanonicalJpeg(oversizedDimensionWebp))
				.isInstanceOf(BusinessValidationException.class)
				.hasMessageContaining("dimensões");
	}

	@Test
	void shouldDownscaleLargeCompressedWebpAndPngUsingSubsampling() throws Exception {
		byte[] largeCompressedWebp = TestImageFixtures.createSolidVp8lWebp(2500, 2500, 15, 90, 180, 255);
		assertThat(largeCompressedWebp.length).isLessThan(1024);

		byte[] processedWebp = service.processToCanonicalJpeg(largeCompressedWebp);
		assertIsJpeg(processedWebp);
		BufferedImage decodedWebp = ImageIO.read(new ByteArrayInputStream(processedWebp));
		assertThat(decodedWebp.getWidth()).isEqualTo(512);
		assertThat(decodedWebp.getHeight()).isEqualTo(512);

		byte[] largePng = TestImageFixtures.createSolidPng(2400, 1600, Color.DARK_GRAY, false);
		byte[] processedPng = service.processToCanonicalJpeg(largePng);
		BufferedImage decodedPng = ImageIO.read(new ByteArrayInputStream(processedPng));
		assertThat(decodedPng.getWidth()).isEqualTo(512);
		assertThat(decodedPng.getHeight()).isEqualTo(341);
	}

	@Test
	void shouldRejectWhenReencodedJpegExceedsMaxFileSizeBytes() throws Exception {
		byte[] smallPngInput = TestImageFixtures.createSolidPng(400, 400, Color.BLUE, false);
		int tightLimit = smallPngInput.length + 100;
		PhotoStorageProperties tightProperties = new PhotoStorageProperties(
				"uploads/team",
				tightLimit,
				6000,
				6000,
				25_000_000L,
				512,
				0.95f);
		ImageProcessingService tightService = new ImageProcessingService(tightProperties);

		byte[] unrestrictedJpeg = service.processToCanonicalJpeg(smallPngInput);
		assertThat(smallPngInput.length).isLessThanOrEqualTo(tightLimit);
		assertThat(unrestrictedJpeg.length).isGreaterThan(tightLimit);

		assertThatThrownBy(() -> tightService.processToCanonicalJpeg(smallPngInput))
				.isInstanceOf(MaxUploadSizeExceededException.class);
	}

	private void assertIsJpeg(byte[] bytes) {
		assertThat(bytes.length).isGreaterThan(3);
		assertThat(bytes[0] & 0xFF).isEqualTo(0xFF);
		assertThat(bytes[1] & 0xFF).isEqualTo(0xD8);
		assertThat(bytes[2] & 0xFF).isEqualTo(0xFF);
	}
}
