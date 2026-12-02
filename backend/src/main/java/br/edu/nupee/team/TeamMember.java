package br.edu.nupee.team;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Integrante (docente ou discente) exibido na seção de equipe do NUPEE.
 */
@Entity
@Table(name = "team_members")
public class TeamMember {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 160)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TeamMemberCategory category;

	@Column(name = "is_coordinator", nullable = false)
	private boolean coordinator = false;

	@Column(length = 160)
	private String role;

	@Column(columnDefinition = "TEXT")
	private String bio;

	@Column(name = "photo_filename", length = 255)
	private String photoFilename;

	@Column(name = "lattes_url", length = 500)
	private String lattesUrl;

	@Column(nullable = false)
	private boolean active = true;

	@Column(name = "display_order", nullable = false)
	private int displayOrder = 0;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected TeamMember() {
	}

	public TeamMember(
			String name,
			TeamMemberCategory category,
			boolean coordinator,
			boolean active,
			int displayOrder) {
		this.name = name;
		this.category = category;
		this.coordinator = coordinator;
		this.active = active;
		this.displayOrder = displayOrder;
	}

	@PrePersist
	void onCreate() {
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

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public TeamMemberCategory getCategory() {
		return category;
	}

	public void setCategory(TeamMemberCategory category) {
		this.category = category;
	}

	public boolean isCoordinator() {
		return coordinator;
	}

	public void setCoordinator(boolean coordinator) {
		this.coordinator = coordinator;
	}

	public String getRole() {
		return role;
	}

	public void setRole(String role) {
		this.role = role;
	}

	public String getBio() {
		return bio;
	}

	public void setBio(String bio) {
		this.bio = bio;
	}

	public String getPhotoFilename() {
		return photoFilename;
	}

	public void setPhotoFilename(String photoFilename) {
		this.photoFilename = photoFilename;
	}

	public String getLattesUrl() {
		return lattesUrl;
	}

	public void setLattesUrl(String lattesUrl) {
		this.lattesUrl = lattesUrl;
	}

	public boolean isActive() {
		return active;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public void setDisplayOrder(int displayOrder) {
		this.displayOrder = displayOrder;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
