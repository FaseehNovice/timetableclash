package data;

import database.CourseDAO;
import database.DatabaseConnection;
import database.OfferingDAO;
import database.ProgramDAO;
import model.AcademicScheme;
import model.Course;
import model.CourseSessionRequirement;
import model.Offering;
import model.Section;

import java.sql.SQLException;
import java.util.List;

/** Repository backed by the COMSATS MySQL database. */
public final class DatabaseRepository implements TimetableRepository {
    private final ProgramDAO programDAO;
    private final CourseDAO courseDAO;
    private final OfferingDAO offeringDAO;

    public DatabaseRepository(DatabaseConnection connection) {
        programDAO = new ProgramDAO(connection);
        courseDAO = new CourseDAO(connection);
        offeringDAO = new OfferingDAO(connection);
    }

    @Override
    public String sourceName() {
        return "MySQL database";
    }

    @Override
    public List<AcademicScheme> findAllSchemes() throws SQLException {
        return programDAO.findAllSchemes();
    }

    @Override
    public Section findDefaultSection(long schemeId) throws SQLException {
        return programDAO.findDefaultSection(schemeId);
    }

    @Override
    public List<Course> findCourses(long schemeId, long semesterId)
            throws SQLException {
        return courseDAO.findCourses(schemeId, semesterId);
    }

    @Override
    public List<Course> findEarlierCourses(long sectionId) throws SQLException {
        return courseDAO.findEarlierCourses(sectionId);
    }

    @Override
    public List<CourseSessionRequirement> findRequirements(List<Long> courseIds)
            throws SQLException {
        return courseDAO.findRequirements(courseIds);
    }

    @Override
    public List<Offering> findCandidateOfferings(long sectionId, long schemeId,
                                                 List<Long> courseIds)
            throws SQLException {
        return offeringDAO.findCandidateOfferings(sectionId, schemeId, courseIds);
    }

    @Override
    public List<Offering> findExistingAllocations(long sectionId)
            throws SQLException {
        return offeringDAO.findExistingAllocations(sectionId);
    }
}
