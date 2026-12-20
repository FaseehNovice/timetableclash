package model;

public record PartChange(int labTheoryId, String courseCode, String sessionType,
                         int fromMinutes, int toMinutes) {

    @Override
    public String toString() {
        return courseCode + " " + ("LAB".equalsIgnoreCase(sessionType) ? "lab" : "theory")
                + ": " + fromMinutes + " → " + toMinutes + " min";
    }
}
