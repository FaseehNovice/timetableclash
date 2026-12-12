package model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the UI needs for one scheme/section: its courses, their session
 * requirements, every offered time slot and allocations of other sections.
 */
public record CourseCatalog(
        AcademicScheme scheme,
        Section section,
        List<Course> courses,
        List<CourseSessionRequirement> requirements,
        List<Offering> offerings,
        List<Offering> lockedAllocations) {

    public CourseCatalog {
        courses = List.copyOf(courses);
        requirements = List.copyOf(requirements);
        offerings = List.copyOf(offerings);
        lockedAllocations = List.copyOf(lockedAllocations);
    }

    public Course course(long courseId) {
        return courses.stream()
                .filter(course -> course.id() == courseId)
                .findFirst()
                .orElse(null);
    }

    public CourseSessionRequirement requirement(long requirementId) {
        return requirements.stream()
                .filter(requirement -> requirement.id() == requirementId)
                .findFirst()
                .orElse(null);
    }

    public List<CourseSessionRequirement> requirementsFor(long courseId) {
        return requirements.stream()
                .filter(requirement -> requirement.courseId() == courseId)
                .toList();
    }

    public List<Offering> offeringsFor(long courseId) {
        return offerings.stream()
                .filter(offering -> offering.courseId() == courseId)
                .toList();
    }

    public String courseTitle(long courseId) {
        Course course = course(courseId);
        return course == null ? "Course " + courseId : course.title();
    }

    /** The professor who teaches most of the course's theory offerings. */
    public String primaryProfessor(long courseId) {
        List<Offering> courseOfferings = new ArrayList<>(offeringsFor(courseId));
        if (courseOfferings.isEmpty()) {
            return "TBA";
        }
        Map<String, Integer> counts = new HashMap<>();
        for (Offering offering : courseOfferings) {
            int weight = "LAB".equalsIgnoreCase(offering.sessionType()) ? 1 : 3;
            counts.merge(offering.teacherName(), weight, Integer::sum);
        }
        return counts.entrySet().stream()
                .max(Comparator.comparingInt(Map.Entry::getValue))
                .map(Map.Entry::getKey)
                .orElse("TBA");
    }
}
