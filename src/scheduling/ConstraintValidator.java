package scheduling;

import model.*;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConstraintValidator {
    private static final LocalTime OPERATING_START = TeachingDay.START;
    private static final LocalTime OPERATING_END = TeachingDay.END;

    private ConstraintValidator() {
    }

    public static boolean isCompatible(Offering offering, List<Offering> selected,
                                       List<Offering> locked, Section section) {
        if (!basicOfferingValid(offering, section)) {
            return false;
        }
        for (Offering existing : selected) {
            if (ConflictDetector.overlaps(offering, existing)) {
                return false;
            }
        }
        for (Offering existing : locked) {
            if (ConflictDetector.conflicts(offering, existing)) {
                return false;
            }
        }
        return true;
    }

    public static ValidationResult validateComplete(List<TimetableItem> items,
                                                    List<CourseSessionRequirement> requirements,
                                                    List<Offering> locked,
                                                    Section section) {
        List<String> errors = new ArrayList<>();
        Set<Long> offeringIds = new HashSet<>();
        Set<String> occurrenceKeys = new HashSet<>();
        List<Offering> selected = new ArrayList<>();
        Map<Long, Integer> counts = new HashMap<>();
        Map<Long, CourseSessionRequirement> requirementById = new HashMap<>();
        for (CourseSessionRequirement requirement : requirements) {
            requirementById.put(requirement.id(), requirement);
        }

        for (TimetableItem item : items) {
            Offering offering = item.offering();
            if (item.occurrenceIndex() <= 0) {
                errors.add("Occurrence index must be positive.");
            }
            String occurrenceKey = item.courseId() + ":"
                    + item.requirementId() + ":" + item.occurrenceIndex();
            if (!occurrenceKeys.add(occurrenceKey)) {
                errors.add("Duplicate occurrence " + occurrenceKey + ".");
            }
            CourseSessionRequirement requirement =
                    requirementById.get(item.requirementId());
            if (requirement == null) {
                errors.add("Unknown session requirement " + item.requirementId()
                        + " for course " + item.courseId() + ".");
            } else {
                if (item.courseId() != offering.courseId()) {
                    errors.add("Timetable item course does not match its offering.");
                }
                if (item.requirementId() != offering.requirementId()) {
                    errors.add("Timetable item requirement does not match its offering.");
                }
                if (!requirement.sessionType().equalsIgnoreCase(
                        offering.sessionType())) {
                    errors.add("Offering session type does not match requirement "
                            + requirement.id() + ".");
                }
                if (requirement.durationMinutes() != offering.durationMinutes()) {
                    errors.add("Offering duration does not match requirement "
                            + requirement.id() + ".");
                }
            }
            if (!offeringIds.add(offering.id())) {
                errors.add("Offering " + offering.id() + " is assigned more than once.");
            }
            if (!basicOfferingValid(offering, section)) {
                errors.add("Offering " + offering.id() + " is invalid for the selected section.");
            }
            for (Offering existing : selected) {
                if (ConflictDetector.overlaps(offering, existing)) {
                    errors.add("Student conflict between " + offering.courseCode()
                            + " and " + existing.courseCode() + ".");
                }
            }
            for (Offering existing : locked) {
                String reason = ConflictDetector.conflictReason(offering, existing);
                if (reason != null) {
                    errors.add(reason + ".");
                }
            }
            selected.add(offering);
            counts.merge(item.requirementId(), 1, Integer::sum);
        }

        for (CourseSessionRequirement requirement : requirements) {
            int actual = counts.getOrDefault(requirement.id(), 0);
            if (actual != requirement.requiredSessions()) {
                errors.add("Course " + requirement.courseId() + " requirement "
                        + requirement.id() + " requires " + requirement.requiredSessions()
                        + " sessions but has " + actual + ".");
            }
        }

        return errors.isEmpty() ? ValidationResult.success()
                : ValidationResult.invalid(errors);
    }

    private static boolean basicOfferingValid(Offering offering, Section section) {
        // Any section of the student's semester or an earlier one may be chosen.
        if (!offering.active()
                || offering.academicSemester() > section.semesterNumber()
                || offering.startTime().isBefore(OPERATING_START)
                || offering.endTime().isAfter(OPERATING_END)
                || offering.startTime().isAfter(offering.endTime())
                || offering.durationMinutes() <= 0
                || offering.durationMinutes() % 30 != 0) {
            return false;
        }
        long minutes = java.time.Duration.between(
                offering.startTime(), offering.endTime()).toMinutes();
        if (minutes != offering.durationMinutes()) {
            return false;
        }
        if (!roomTypeFits(offering.requiredRoomType(), offering.roomType())) {
            return false;
        }
        return offering.startTime().getMinute() % 30 == 0
                && offering.endTime().getMinute() % 30 == 0;
    }

    /** A lecture may be held in a lab; a lab session needs a lab. */
    public static boolean roomTypeFits(String required, String actual) {
        return required.equalsIgnoreCase(actual)
                || ("CLASSROOM".equalsIgnoreCase(required) && "LAB".equalsIgnoreCase(actual));
    }
}
