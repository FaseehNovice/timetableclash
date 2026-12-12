package data;

import model.AcademicScheme;
import model.Course;
import model.CourseSessionRequirement;
import model.Offering;
import model.Section;

import java.sql.SQLException;
import java.util.List;

/** Source of schemes, courses and offerings (the MySQL database). */
public interface TimetableRepository {
    String sourceName();

    List<AcademicScheme> findAllSchemes() throws SQLException;

    Section findDefaultSection(long schemeId) throws SQLException;

    List<Course> findCourses(long schemeId, long semesterId) throws SQLException;

    /** Courses taught this term to semesters before the section's own. */
    List<Course> findEarlierCourses(long sectionId) throws SQLException;

    List<CourseSessionRequirement> findRequirements(List<Long> courseIds)
            throws SQLException;

    List<Offering> findCandidateOfferings(long sectionId, long schemeId,
                                          List<Long> courseIds) throws SQLException;

    List<Offering> findExistingAllocations(long sectionId) throws SQLException;
}
