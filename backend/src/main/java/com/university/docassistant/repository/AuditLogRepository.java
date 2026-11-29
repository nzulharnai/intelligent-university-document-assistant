package com.university.docassistant.repository;

import com.university.docassistant.entity.AuditLog;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/** Read side of the journal; entries are only ever written by AuditService (append-only, see AuditLogMigration). */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    @Query("SELECT DISTINCT a.action FROM AuditLog a")
    List<String> findDistinctActions();

    /**
     * The journal's filters (GET /admin/audit, /export); every argument may be null. {@code from} inclusive,
     * {@code to} exclusive; {@code actorPattern} is a LikePatterns.contains pattern over the lower-case e-mail.
     */
    static Specification<AuditLog> filter(LocalDateTime from, LocalDateTime to, String actorPattern, String action,
                                          Long courseId) {
        return (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> where = new java.util.ArrayList<>();
            if (from != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                where.add(cb.lessThan(root.get("createdAt"), to));
            }
            if (actorPattern != null) {
                where.add(cb.like(cb.lower(root.get("actorEmail")), actorPattern, '\\'));
            }
            if (action != null) {
                where.add(cb.equal(root.get("action"), action));
            }
            if (courseId != null) {
                where.add(cb.equal(root.get("courseId"), courseId));
            }
            return cb.and(where.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }
}
