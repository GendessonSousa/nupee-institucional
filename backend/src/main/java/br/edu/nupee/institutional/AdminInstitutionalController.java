package br.edu.nupee.institutional;

import br.edu.nupee.institutional.dto.InstitutionalInfoResponse;
import br.edu.nupee.institutional.dto.UpdateInstitutionalInfoRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints administrativos das informações institucionais (Issue #10).
 *
 * <p><strong>Aviso de segurança:</strong> este controller ainda não possui autenticação nem
 * autorização configuradas e não deve ser exposto em produção antes da implementação da
 * segurança prevista na Issue #15.
 */
@RestController
@RequestMapping("/api/admin/institutional")
public class AdminInstitutionalController {

	private final InstitutionalService institutionalService;

	public AdminInstitutionalController(InstitutionalService institutionalService) {
		this.institutionalService = institutionalService;
	}

	@GetMapping
	public InstitutionalInfoResponse getInstitutionalInfo() {
		return institutionalService.getInstitutionalInfo();
	}

	@PutMapping
	public InstitutionalInfoResponse updateInstitutionalInfo(
			@Valid @RequestBody UpdateInstitutionalInfoRequest request) {
		return institutionalService.updateInstitutionalInfo(request);
	}
}
