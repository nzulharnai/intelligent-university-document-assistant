package com.university.docassistant.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * US-17: the latest completeness check of a syllabus, one row per document (a new check overwrites it). Goes away
 * with its document or course. {@code textFingerprint} identifies the text and dictionary it was made from
 * (SyllabusCheckService.fingerprint): the same value means "nothing changed", and a repeated check then reuses this
 * row instead of asking the AI again.
 */
@Entity
@Table(name = "syllabus_checks", indexes = @Index(name = "idx_syllabus_checks_course_id", columnList = "course_id"))
@Getter
@Setter
@NoArgsConstructor
public class SyllabusCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    private Document document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SyllabusCheckStatus status;

    /** One entry per {@link SyllabusSection}, in its order. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<SyllabusSectionResult> sections = new ArrayList<>();

    /** Why the check is FAILED or only partly done ("ИИ недоступен ..."); null when there is nothing to say. */
    @Column(length = 500)
    private String message;

    /** The AI was needed but not configured: only keywords were used, a check with AI on should run again. */
    @Column(name = "keywords_only", nullable = false)
    private boolean keywordsOnly;

    @Column(name = "text_fingerprint", length = 64)
    private String textFingerprint;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;
}
