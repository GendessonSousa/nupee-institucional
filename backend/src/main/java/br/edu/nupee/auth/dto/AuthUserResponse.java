package br.edu.nupee.auth.dto;

/**
 * Representação segura do administrador autenticado, sem expor hash ou metadados internos.
 */
public record AuthUserResponse(
		String id,
		String name,
		String email) {
}
