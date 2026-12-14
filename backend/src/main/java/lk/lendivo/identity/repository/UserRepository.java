package lk.lendivo.identity.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    @Override
    @EntityGraph(attributePaths = "roles")
    Page<User> findAll(Specification<User> spec, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where lower(trim(u.email)) = :normalizedEmail")
    Optional<User> findWithRolesByNormalizedEmail(@Param("normalizedEmail") String normalizedEmail);

    @Query("select count(u) > 0 from User u where lower(trim(u.email)) = :normalizedEmail")
    boolean existsByNormalizedEmail(@Param("normalizedEmail") String normalizedEmail);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(UUID id);

    long countByAccountStatusIgnoreCase(String accountStatus);

    @Query("select count(distinct u) from User u join u.roles r where r.roleCode = :roleCode")
    long countByRoleCode(@Param("roleCode") RoleCode roleCode);
}
