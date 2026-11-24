package com.university.docassistant.dto;

/** The dashboard's cards. */
public final class DashboardDtos {

    private DashboardDtos() {
    }

    /**
     * GET /dashboard/teacher-summary, over the courses the user teaches (all of them for ADMIN): {@code toReview}
     * handed-in work not graded yet, {@code weekSuggestions} AI week hints not accepted yet, {@code courses}.
     */
    public record TeacherSummary(long toReview, long weekSuggestions, long courses) {
    }
}
