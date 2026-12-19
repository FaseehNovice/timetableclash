package model;

// A lab/theory part whose length is not a whole number of class periods,
// and the length it gets (rounded up to whole periods).
public record PartChange(int labTheoryId, String courseCode, String sessionType,
                         int fromMinutes, int toMinutes) {

    @Override
    public String toString() {
        return courseCode + " " + ("LAB".equalsIgnoreCase(sessionType) ? "lab" : "theory")
                + ": " + fromMinutes + " → " + toMinutes + " min";
    }
}
