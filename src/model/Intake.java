package model;

public record Intake(
        int id,
        String name,
        int year,
        int currentSemester,
        String programName,
        int programId) {

    public String season() {
        String upper = name.toUpperCase();
        if (upper.startsWith("FA")) {
            return "Fall";
        }
        if (upper.startsWith("SP")) {
            return "Spring";
        }
        return null;
    }
}
