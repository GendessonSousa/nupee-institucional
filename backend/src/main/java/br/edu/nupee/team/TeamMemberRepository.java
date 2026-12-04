package br.edu.nupee.team;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

	List<TeamMember> findAllByActiveTrueOrderByCoordinatorDescDisplayOrderAscNameAsc();

	List<TeamMember> findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc();

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT m FROM TeamMember m WHERE m.id = :id")
	Optional<TeamMember> findByIdForUpdate(@Param("id") Long id);
}
