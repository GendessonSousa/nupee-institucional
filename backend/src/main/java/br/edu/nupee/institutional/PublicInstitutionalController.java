package br.edu.nupee.institutional;

import br.edu.nupee.institutional.dto.InstitutionalInfoResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/institutional")
public class PublicInstitutionalController {

	private final InstitutionalService institutionalService;

	public PublicInstitutionalController(InstitutionalService institutionalService) {
		this.institutionalService = institutionalService;
	}

	@GetMapping
	public InstitutionalInfoResponse getInstitutionalInfo() {
		return institutionalService.getInstitutionalInfo();
	}
}
