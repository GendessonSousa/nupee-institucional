package br.edu.nupee.media;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/**
 * Garante que o limite máximo de requisição multipart do servlet acompanhe o limite
 * configurado para upload de fotos mantendo margem para sobrecarga de cabeçalhos/boundaries.
 */
@Configuration(proxyBeanMethods = false)
class MultipartStorageConfiguration {

	static final long MULTIPART_OVERHEAD_BYTES = DataSize.ofMegabytes(1).toBytes();

	@Bean
	static BeanPostProcessor multipartPropertiesConsistencyPostProcessor() {
		return new BeanPostProcessor() {
			@Override
			public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
				if (bean instanceof MultipartProperties multipartProperties) {
					DataSize maxFileSize = multipartProperties.getMaxFileSize();
					if (maxFileSize != null) {
						DataSize minRequestSize = DataSize.ofBytes(maxFileSize.toBytes() + MULTIPART_OVERHEAD_BYTES);
						if (multipartProperties.getMaxRequestSize() == null
								|| multipartProperties.getMaxRequestSize().compareTo(minRequestSize) < 0) {
							multipartProperties.setMaxRequestSize(minRequestSize);
						}
					}
				}
				return bean;
			}
		};
	}
}
