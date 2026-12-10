package lk.lendivo.identity.repository;

import java.util.Optional;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByRoleCode(RoleCode roleCode);
}
