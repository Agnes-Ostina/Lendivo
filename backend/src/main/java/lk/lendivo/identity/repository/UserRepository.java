package lk.lendivo.identity.repository;

import java.util.Optional;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where lower(trim(u.email)) = :normalizedEmail")
    Optional<User> findWithRolesByNormalizedEmail(@Param("normalizedEmail") String normalizedEmail);

    @Query("select count(u) > 0 from User u where lower(trim(u.email)) = :normalizedEmail")
    boolean existsByNormalizedEmail(@Param("normalizedEmail") String normalizedEmail);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(UUID id);
}
