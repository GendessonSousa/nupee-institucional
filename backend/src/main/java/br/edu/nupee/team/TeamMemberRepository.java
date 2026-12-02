package br.edu.nupee.team;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

	List<TeamMember> findAllByActiveTrueOrderByCoordinatorDescDisplayOrderAscNameAsc();

	List<TeamMember> findAllByOrderByCoordinatorDescDisplayOrderAscNameAsc();
}
