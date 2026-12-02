package br.edu.nupee.institutional;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Registro singleton (id = 1) com as informações institucionais públicas do NUPEE.
 */
@Entity
@Table(name = "institutional_info")
public class InstitutionalInfo {

	public static final long SINGLETON_ID = 1L;

	@Id
	private Long id = SINGLETON_ID;

	@Column(name = "hero_eyebrow", nullable = false, length = 120)
	private String heroEyebrow;

	@Column(name = "hero_description", nullable = false, columnDefinition = "TEXT")
	private String heroDescription;

	@Column(name = "quote_text", columnDefinition = "TEXT")
	private String quoteText;

	@Column(name = "quote_author", length = 160)
	private String quoteAuthor;

	@Column(name = "about_summary", nullable = false, columnDefinition = "TEXT")
	private String aboutSummary;

	@Column(name = "partner_name", nullable = false, length = 200)
	private String partnerName;

	@Column(name = "partner_description", nullable = false, columnDefinition = "TEXT")
	private String partnerDescription;

	@Column(name = "partner_url", nullable = false, length = 500)
	private String partnerUrl;

	@Column(name = "teaching_description", nullable = false, columnDefinition = "TEXT")
	private String teachingDescription;

	@Column(name = "research_description", nullable = false, columnDefinition = "TEXT")
	private String researchDescription;

	@Column(name = "extension_description", nullable = false, columnDefinition = "TEXT")
	private String extensionDescription;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String mission;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String vision;

	@Column(name = "institutional_values", nullable = false, columnDefinition = "TEXT")
	private String values;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String objectives;

	@Column(name = "footer_summary", nullable = false, columnDefinition = "TEXT")
	private String footerSummary;

	@Column(name = "contact_email", nullable = false, length = 255)
	private String contactEmail;

	@Column(name = "instagram_handle", nullable = false, length = 100)
	private String instagramHandle;

	@Column(name = "instagram_url", nullable = false, length = 500)
	private String instagramUrl;

	@Column(name = "group_photo_filename", length = 255)
	private String groupPhotoFilename;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected InstitutionalInfo() {
	}

	@PrePersist
	void onCreate() {
		if (this.id == null) {
			this.id = SINGLETON_ID;
		}
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public String getHeroEyebrow() {
		return heroEyebrow;
	}

	public void setHeroEyebrow(String heroEyebrow) {
		this.heroEyebrow = heroEyebrow;
	}

	public String getHeroDescription() {
		return heroDescription;
	}

	public void setHeroDescription(String heroDescription) {
		this.heroDescription = heroDescription;
	}

	public String getQuoteText() {
		return quoteText;
	}

	public void setQuoteText(String quoteText) {
		this.quoteText = quoteText;
	}

	public String getQuoteAuthor() {
		return quoteAuthor;
	}

	public void setQuoteAuthor(String quoteAuthor) {
		this.quoteAuthor = quoteAuthor;
	}

	public String getAboutSummary() {
		return aboutSummary;
	}

	public void setAboutSummary(String aboutSummary) {
		this.aboutSummary = aboutSummary;
	}

	public String getPartnerName() {
		return partnerName;
	}

	public void setPartnerName(String partnerName) {
		this.partnerName = partnerName;
	}

	public String getPartnerDescription() {
		return partnerDescription;
	}

	public void setPartnerDescription(String partnerDescription) {
		this.partnerDescription = partnerDescription;
	}

	public String getPartnerUrl() {
		return partnerUrl;
	}

	public void setPartnerUrl(String partnerUrl) {
		this.partnerUrl = partnerUrl;
	}

	public String getTeachingDescription() {
		return teachingDescription;
	}

	public void setTeachingDescription(String teachingDescription) {
		this.teachingDescription = teachingDescription;
	}

	public String getResearchDescription() {
		return researchDescription;
	}

	public void setResearchDescription(String researchDescription) {
		this.researchDescription = researchDescription;
	}

	public String getExtensionDescription() {
		return extensionDescription;
	}

	public void setExtensionDescription(String extensionDescription) {
		this.extensionDescription = extensionDescription;
	}

	public String getMission() {
		return mission;
	}

	public void setMission(String mission) {
		this.mission = mission;
	}

	public String getVision() {
		return vision;
	}

	public void setVision(String vision) {
		this.vision = vision;
	}

	public String getValues() {
		return values;
	}

	public void setValues(String values) {
		this.values = values;
	}

	public String getObjectives() {
		return objectives;
	}

	public void setObjectives(String objectives) {
		this.objectives = objectives;
	}

	public String getFooterSummary() {
		return footerSummary;
	}

	public void setFooterSummary(String footerSummary) {
		this.footerSummary = footerSummary;
	}

	public String getContactEmail() {
		return contactEmail;
	}

	public void setContactEmail(String contactEmail) {
		this.contactEmail = contactEmail;
	}

	public String getInstagramHandle() {
		return instagramHandle;
	}

	public void setInstagramHandle(String instagramHandle) {
		this.instagramHandle = instagramHandle;
	}

	public String getInstagramUrl() {
		return instagramUrl;
	}

	public void setInstagramUrl(String instagramUrl) {
		this.instagramUrl = instagramUrl;
	}

	public String getGroupPhotoFilename() {
		return groupPhotoFilename;
	}

	public void setGroupPhotoFilename(String groupPhotoFilename) {
		this.groupPhotoFilename = groupPhotoFilename;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
