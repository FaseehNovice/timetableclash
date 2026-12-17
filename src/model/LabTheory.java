package model;

public record LabTheory(
        int id,
        int courseId,
        String sessionType,
        int durationMinutes,
        int sessionsPerWeek) {

    public boolean isLab() {
        return "LAB".equalsIgnoreCase(sessionType);
    }
}
