package com.university.docassistant.util;

/**
 * A vector as a PostgreSQL array literal, "{0.1,-0.2,...}", for {@code CAST(? AS real[])}: one text parameter
 * instead of a JDBC Array, so it works the same in JdbcTemplate and in a Spring Data native query.
 */
public final class PgArrays {

    private PgArrays() {
    }

    public static String toRealArray(float[] vector) {
        StringBuilder text = new StringBuilder(vector.length * 12).append('{');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                text.append(',');
            }
            text.append(vector[i]);
        }
        return text.append('}').toString();
    }
}
