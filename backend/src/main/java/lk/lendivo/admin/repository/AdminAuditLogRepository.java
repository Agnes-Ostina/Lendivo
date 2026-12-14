package lk.lendivo.admin.repository;

import java.util.List;
import java.util.UUID;
import lk.lendivo.admin.domain.AdminAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AdminAuditLogRepository
        extends JpaRepository<AdminAuditLog, UUID>, JpaSpecificationExecutor<AdminAuditLog> {

    @Override
    @EntityGraph(attributePaths = {"adminUser"})
    Page<AdminAuditLog> findAll(Specification<AdminAuditLog> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"adminUser"})
    List<AdminAuditLog> findTop8ByOrderByCreatedAtDesc();
}
