package model;

public record Course(
        long id,
        String code,
        String title,
        int creditHours,
        String courseType,
        String department,
        String description,
        boolean compulsory,
        String category) {

    private static final String EARLIER_PREFIX = "Earlier semester ";

    /**
     * A course of an earlier semester that the student may take again or catch up on.
     * It is never pre-selected.
     */
    public static Course fromEarlierSemester(Course course, int semesterNumber) {
        return new Course(course.id, course.code, course.title, course.creditHours,
                course.courseType, course.department, course.description, false,
                EARLIER_PREFIX + semesterNumber);
    }

    /** The semester this course belongs to if it is from an earlier semester, else 0. */
    public int earlierSemester() {
        if (category == null || !category.startsWith(EARLIER_PREFIX)) {
            return 0;
        }
        return Integer.parseInt(category.substring(EARLIER_PREFIX.length()).trim());
    }
}
