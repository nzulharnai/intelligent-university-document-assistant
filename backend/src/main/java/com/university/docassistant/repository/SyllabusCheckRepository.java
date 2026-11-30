package com.university.docassistant.repository;

import com.university.docassistant.entity.DocumentCategory;
import com.university.docassistant.entity.SyllabusCheck;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** US-17: the latest check of each syllabus, and what the check and the dean's office summary read. */
@Repository
public interface SyllabusCheckRepository extends JpaRepository<SyllabusCheck, Long> {

    Optional<SyllabusCheck> findByDocumentId(Long documentId);

    List<SyllabusCheck> findByDocumentIdIn(Collection<Long> documentIds);

    /** What a check needs about the document; {@code teacherId} null when the course has no teacher. */
    record CheckSource(Long id, DocumentCategory category, String originalFileName, String maskedText, Long courseId,
                       String courseCode, String courseTitle, Long teacherId) {
    }

    @Query("""
            SELECT new com.university.docassistant.repository.SyllabusCheckRepository$CheckSource(
                d.id, d.category, d.originalFileName, d.maskedText, c.id, c.code, c.title, t.id)
            FROM Document d JOIN d.course c LEFT JOIN c.teacher t WHERE d.id = :id
            """)
    Optional<CheckSource> findCheckSource(@Param("id") Long id);

    /** One SYLLABUS document of the summary, with its course and teacher. */
    record SyllabusRow(Long documentId, String documentName, LocalDateTime uploadedAt, Long courseId,
                       String courseCode, String courseTitle, String teacherName, String teacherEmail) {
    }

    /** Every SYLLABUS document, of one course when {@code courseId} is given; by course code, then newest first. */
    @Query("""
            SELECT new com.university.docassistant.repository.SyllabusCheckRepository$SyllabusRow(
                d.id, d.originalFileName, d.uploadedAt, c.id, c.code, c.title, t.fullName, t.email)
            FROM Document d JOIN d.course c LEFT JOIN c.teacher t
            WHERE d.category = com.university.docassistant.entity.DocumentCategory.SYLLABUS
              AND (:courseId IS NULL OR c.id = :courseId)
            ORDER BY c.code, c.title, d.uploadedAt DESC, d.id DESC
            """)
    List<SyllabusRow> findSyllabi(@Param("courseId") Long courseId);
}
