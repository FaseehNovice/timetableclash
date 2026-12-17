package model;

public record Course(
        int id,
        String code,
        String title,
        int creditHours,
        boolean compulsory,
        int earlierSemester) {

    public boolean fromEarlierSemester() {
        return earlierSemester > 0;
    }
}
