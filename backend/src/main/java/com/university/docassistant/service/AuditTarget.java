package com.university.docassistant.service;

/**
 * What an audit event is about: {@code type} and {@code id} of the object, and the course it belongs to (for the
 * journal's course filter). Any part may be null.
 */
public record AuditTarget(String type, Long id, Long courseId) {

    public static final String DOCUMENT = "DOCUMENT";
    public static final String COURSE = "COURSE";
    public static final String ASSIGNMENT = "ASSIGNMENT";
    public static final String TASK = "TASK";
    public static final String SUBMISSION = "SUBMISSION";
    public static final String USER = "USER";
    public static final String AUDIT_LOG = "AUDIT_LOG";

    public static final AuditTarget NONE = new AuditTarget(null, null, null);

    public static AuditTarget document(Long id, Long courseId) {
        return new AuditTarget(DOCUMENT, id, courseId);
    }

    public static AuditTarget course(Long id) {
        return new AuditTarget(COURSE, id, id);
    }

    public static AuditTarget assignment(Long id, Long courseId) {
        return new AuditTarget(ASSIGNMENT, id, courseId);
    }

    public static AuditTarget task(Long id, Long courseId) {
        return new AuditTarget(TASK, id, courseId);
    }

    /** One hand-in file (task_submissions.id) of a task in the course. */
    public static AuditTarget submission(Long id, Long courseId) {
        return new AuditTarget(SUBMISSION, id, courseId);
    }

    public static AuditTarget user(Long id) {
        return new AuditTarget(USER, id, null);
    }

    /** Only the course: an event about the course's content as a whole (an AI question over a course). */
    public static AuditTarget inCourse(Long courseId) {
        return new AuditTarget(null, null, courseId);
    }
}
