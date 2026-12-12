-- COMSATS Timetable Optimizer
-- MySQL 8.x schema (tables only). Load the data afterwards with sql/comsats_timetable_data.sql.
-- Rooms, room/teacher availability and saved timetables are not part of this schema.

CREATE DATABASE IF NOT EXISTS comsats_timetable
    COLLATE utf8mb4_unicode_ci;

USE comsats_timetable;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS timetable_items;
DROP TABLE IF EXISTS timetables;
DROP TABLE IF EXISTS students;
DROP TABLE IF EXISTS course_offerings;
DROP TABLE IF EXISTS room_availability;
DROP TABLE IF EXISTS teacher_availability;
DROP TABLE IF EXISTS time_slots;
DROP TABLE IF EXISTS rooms;
DROP TABLE IF EXISTS teachers;
DROP TABLE IF EXISTS course_session_requirements;
DROP TABLE IF EXISTS scheme_courses;
DROP TABLE IF EXISTS courses;
DROP TABLE IF EXISTS sections;
DROP TABLE IF EXISTS semesters;
DROP TABLE IF EXISTS cohorts;
DROP TABLE IF EXISTS academic_schemes;
DROP TABLE IF EXISTS programs;
SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE programs (
    program_id BIGINT PRIMARY KEY,
    program_name VARCHAR(120) NOT NULL,
    degree_title VARCHAR(120) NOT NULL,
    department VARCHAR(120) NOT NULL,
    duration_years TINYINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE KEY uq_program_name (program_name)
);

CREATE TABLE academic_schemes (
    scheme_id BIGINT PRIMARY KEY,
    scheme_name VARCHAR(120) NOT NULL,
    program_id BIGINT NOT NULL,
    admission_batch VARCHAR(40) NOT NULL,
    academic_year SMALLINT NOT NULL,
    current_semester TINYINT NOT NULL,
    -- source_type VARCHAR(40) NOT NULL,
    -- source_url VARCHAR(500),
    -- is_verified_official BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_scheme_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    UNIQUE KEY uq_scheme_program_batch (program_id, admission_batch, academic_year)
);

CREATE TABLE cohorts (
    cohort_id BIGINT PRIMARY KEY,
    cohort_name VARCHAR(120) NOT NULL,
    program_id BIGINT NOT NULL,
    scheme_id BIGINT NOT NULL,
    admission_batch VARCHAR(40) NOT NULL,
    academic_year SMALLINT NOT NULL,
    current_semester TINYINT NOT NULL,
    CONSTRAINT fk_cohort_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    CONSTRAINT fk_cohort_scheme FOREIGN KEY (scheme_id) REFERENCES academic_schemes(scheme_id),
    UNIQUE KEY uq_cohort_scheme_batch (scheme_id, admission_batch)
);

CREATE TABLE semesters (
    semester_id BIGINT PRIMARY KEY,
    scheme_id BIGINT NOT NULL,
    semester_number TINYINT NOT NULL,
    semester_name VARCHAR(80) NOT NULL,
    CONSTRAINT fk_semester_scheme FOREIGN KEY (scheme_id) REFERENCES academic_schemes(scheme_id),
    UNIQUE KEY uq_semester_scheme_number (scheme_id, semester_number)
);

CREATE TABLE sections (
    section_id BIGINT PRIMARY KEY,
    section_name VARCHAR(40) NOT NULL,
    semester_id BIGINT NOT NULL,
    program_id BIGINT NOT NULL,
    cohort_id BIGINT NOT NULL,
    -- student_capacity SMALLINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_section_semester FOREIGN KEY (semester_id) REFERENCES semesters(semester_id),
    CONSTRAINT fk_section_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    CONSTRAINT fk_section_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(cohort_id),
    UNIQUE KEY uq_section_name_semester (semester_id, section_name)
);

CREATE TABLE courses (
    course_id BIGINT PRIMARY KEY,
    course_code VARCHAR(20) NOT NULL,
    course_title VARCHAR(180) NOT NULL,
    credit_hours TINYINT NOT NULL,
    course_type VARCHAR(40) NOT NULL,
    department VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    -- data_source VARCHAR(80) NOT NULL,
    UNIQUE KEY uq_course_code (course_code)
);

CREATE TABLE scheme_courses (
    scheme_id BIGINT,
    course_id BIGINT,
    semester_id BIGINT,
    course_category VARCHAR(80) NOT NULL,
    is_compulsory BOOLEAN NOT NULL,
    -- prerequisite_info VARCHAR(300),
    PRIMARY KEY (scheme_id, course_id, semester_id),
    CONSTRAINT fk_scheme_course_scheme FOREIGN KEY (scheme_id) REFERENCES academic_schemes(scheme_id),
    CONSTRAINT fk_scheme_course_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    CONSTRAINT fk_scheme_course_semester FOREIGN KEY (semester_id) REFERENCES semesters(semester_id)
);

CREATE TABLE course_session_requirements (
    requirement_id BIGINT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    session_type VARCHAR(40) NOT NULL,
    duration_minutes SMALLINT NOT NULL,
    required_sessions TINYINT NOT NULL,
    -- required_room_type VARCHAR(40) NOT NULL,
    -- required_equipment VARCHAR(300),
    CONSTRAINT fk_requirement_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    UNIQUE KEY uq_requirement_course_id (course_id, requirement_id),
    UNIQUE KEY uq_requirement_course_type_duration (course_id, session_type, duration_minutes),
    CHECK (duration_minutes > 0 AND duration_minutes % 30 = 0),
    CHECK (required_sessions > 0)
);

CREATE TABLE teachers (
    teacher_id BIGINT PRIMARY KEY,
    teacher_name VARCHAR(160) NOT NULL,
    department VARCHAR(120) NOT NULL,
    designation VARCHAR(120) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    -- data_source VARCHAR(80) NOT NULL,
    UNIQUE KEY uq_teacher_name_department (teacher_name, department)
);

-- CREATE TABLE teacher_availability (
--     availability_id BIGINT PRIMARY KEY,
--     teacher_id BIGINT NOT NULL,
--     day_of_week VARCHAR(12) NOT NULL,
--     start_time TIME NOT NULL,
--     end_time TIME NOT NULL,
--     is_available BOOLEAN NOT NULL DEFAULT TRUE,
--     CONSTRAINT fk_teacher_availability_teacher FOREIGN KEY (teacher_id) REFERENCES teachers(teacher_id),
--     UNIQUE KEY uq_teacher_availability (teacher_id, day_of_week, start_time, end_time),
--     CHECK (start_time < end_time)
-- );


CREATE TABLE time_slots (
    time_slot_id BIGINT PRIMARY KEY,
    day_of_week VARCHAR(12) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    period_number TINYINT NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE KEY uq_time_slot_day_period (day_of_week, period_number),
    CHECK (start_time < end_time)
);

CREATE TABLE course_offerings (
    offering_id BIGINT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    section_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    session_requirement_id BIGINT NOT NULL,
    day_of_week VARCHAR(12) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    academic_semester TINYINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    is_locked BOOLEAN NOT NULL DEFAULT FALSE,
    data_source VARCHAR(80) NOT NULL,
    class_group VARCHAR(10) NOT NULL DEFAULT '',
    CONSTRAINT fk_offering_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    CONSTRAINT fk_offering_section FOREIGN KEY (section_id) REFERENCES sections(section_id),
    CONSTRAINT fk_offering_teacher FOREIGN KEY (teacher_id) REFERENCES teachers(teacher_id),
    CONSTRAINT fk_offering_requirement FOREIGN KEY (session_requirement_id)
        REFERENCES course_session_requirements(requirement_id),
    CONSTRAINT fk_offering_course_requirement
        FOREIGN KEY (course_id, session_requirement_id)
        REFERENCES course_session_requirements(course_id, requirement_id),
    UNIQUE KEY uq_offering_slot (section_id, class_group, session_requirement_id, day_of_week, start_time, teacher_id),
    UNIQUE KEY uq_offering_item_identity
        (offering_id, course_id, session_requirement_id),
    INDEX idx_offering_course_section (course_id, section_id, status),
    INDEX idx_offering_teacher_slot (teacher_id, day_of_week, start_time, end_time),
    -- INDEX idx_offering_room_slot (room_id, day_of_week, start_time, end_time),
    CHECK (start_time < end_time)
);

CREATE TABLE students (
    student_id BIGINT PRIMARY KEY,
    student_name VARCHAR(160) NOT NULL,
    registration_number VARCHAR(40) NOT NULL,
    program_id BIGINT NOT NULL,
    cohort_id BIGINT NOT NULL,
    semester_id BIGINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_student_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    CONSTRAINT fk_student_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(cohort_id),
    CONSTRAINT fk_student_semester FOREIGN KEY (semester_id) REFERENCES semesters(semester_id),
    -- CONSTRAINT fk_student_section FOREIGN KEY (section_id) REFERENCES sections(section_id),
    UNIQUE KEY uq_student_registration (registration_number)
);
