package model;

import datastructures.ArrayList;

// One row of the offerings screen: a curriculum course of the chosen semester
// and, when it is offered, one of its offered sections with its teachers and
// how many of its weekly classes are in the timetable.
public record OfferingRow(
        CurriculumEntry entry,
        CourseOffering offering,
        ArrayList<LabTheory> parts,
        ArrayList<TeacherAssignment> assignments,
        int scheduledSessions) {

    public enum Status { NOT_OFFERED, NO_SESSIONS, UNASSIGNED, PARTLY_ASSIGNED, ASSIGNED }

    public boolean offered() {
        return offering != null;
    }

    public int requiredSessions() {
        int total = 0;
        for (LabTheory part : parts) {
            total += part.sessionsPerWeek();
        }
        return total;
    }

    public TeacherAssignment assignmentFor(int labTheoryId) {
        for (TeacherAssignment assignment : assignments) {
            if (assignment.labTheoryId() == labTheoryId) {
                return assignment;
            }
        }
        return null;
    }

    public Status status() {
        if (offering == null) {
            return Status.NOT_OFFERED;
        }
        if (parts.isEmpty()) {
            return Status.NO_SESSIONS;
        }
        int assigned = 0;
        for (LabTheory part : parts) {
            TeacherAssignment assignment = assignmentFor(part.id());
            if (assignment != null && !assignment.isPlaceholder()) {
                assigned++;
            }
        }
        if (assigned == 0) {
            return Status.UNASSIGNED;
        }
        return assigned == parts.size() ? Status.ASSIGNED : Status.PARTLY_ASSIGNED;
    }

    public String teacherText() {
        if (offering == null) {
            return "-";
        }
        if (assignments.isEmpty()) {
            return "Not assigned";
        }
        StringBuilder text = new StringBuilder();
        for (LabTheory part : parts) {
            TeacherAssignment assignment = assignmentFor(part.id());
            if (text.length() > 0) {
                text.append("  ·  ");
            }
            text.append(part.isLab() ? "Lab: " : "Theory: ")
                    .append(assignment == null ? "—" : assignment.teacherName());
        }
        return text.toString();
    }
}
