-- COMSATS Timetable Optimizer
-- MySQL 8.x schema and illustrative sample data
-- Official curriculum metadata is marked as verified; all instructor/room allocations
-- in this script are illustrative and must not be presented as official CUI allocations.

CREATE DATABASE IF NOT EXISTS comsats_timetable
    CHARACTER SET utf8mb4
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
) ENGINE=InnoDB;

CREATE TABLE academic_schemes (
    scheme_id BIGINT PRIMARY KEY,
    scheme_name VARCHAR(120) NOT NULL,
    program_id BIGINT NOT NULL,
    admission_batch VARCHAR(40) NOT NULL,
    academic_year SMALLINT NOT NULL,
    current_semester TINYINT NOT NULL,
    source_type VARCHAR(40) NOT NULL,
    source_url VARCHAR(500) NULL,
    is_verified_official BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_scheme_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    UNIQUE KEY uq_scheme_program_batch (program_id, admission_batch, academic_year)
) ENGINE=InnoDB;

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
) ENGINE=InnoDB;

CREATE TABLE semesters (
    semester_id BIGINT PRIMARY KEY,
    scheme_id BIGINT NOT NULL,
    semester_number TINYINT NOT NULL,
    semester_name VARCHAR(80) NOT NULL,
    CONSTRAINT fk_semester_scheme FOREIGN KEY (scheme_id) REFERENCES academic_schemes(scheme_id),
    UNIQUE KEY uq_semester_scheme_number (scheme_id, semester_number)
) ENGINE=InnoDB;

CREATE TABLE sections (
    section_id BIGINT PRIMARY KEY,
    section_name VARCHAR(40) NOT NULL,
    semester_id BIGINT NOT NULL,
    program_id BIGINT NOT NULL,
    cohort_id BIGINT NOT NULL,
    student_capacity SMALLINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_section_semester FOREIGN KEY (semester_id) REFERENCES semesters(semester_id),
    CONSTRAINT fk_section_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    CONSTRAINT fk_section_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(cohort_id),
    UNIQUE KEY uq_section_name_semester (semester_id, section_name)
) ENGINE=InnoDB;

CREATE TABLE courses (
    course_id BIGINT PRIMARY KEY,
    course_code VARCHAR(20) NOT NULL,
    course_title VARCHAR(180) NOT NULL,
    credit_hours TINYINT NOT NULL,
    course_type VARCHAR(40) NOT NULL,
    department VARCHAR(120) NOT NULL,
    description VARCHAR(500) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    data_source VARCHAR(80) NOT NULL,
    UNIQUE KEY uq_course_code (course_code)
) ENGINE=InnoDB;

CREATE TABLE scheme_courses (
    scheme_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    semester_id BIGINT NOT NULL,
    course_category VARCHAR(80) NOT NULL,
    is_compulsory BOOLEAN NOT NULL,
    prerequisite_info VARCHAR(300) NULL,
    PRIMARY KEY (scheme_id, course_id, semester_id),
    CONSTRAINT fk_scheme_course_scheme FOREIGN KEY (scheme_id) REFERENCES academic_schemes(scheme_id),
    CONSTRAINT fk_scheme_course_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    CONSTRAINT fk_scheme_course_semester FOREIGN KEY (semester_id) REFERENCES semesters(semester_id),
    INDEX idx_scheme_course_semester (semester_id)
) ENGINE=InnoDB;

CREATE TABLE course_session_requirements (
    requirement_id BIGINT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    session_type VARCHAR(40) NOT NULL,
    duration_minutes SMALLINT NOT NULL,
    required_sessions TINYINT NOT NULL,
    required_room_type VARCHAR(40) NOT NULL,
    required_equipment VARCHAR(300) NULL,
    CONSTRAINT fk_requirement_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    UNIQUE KEY uq_requirement_course_id (course_id, requirement_id),
    UNIQUE KEY uq_requirement_course_type_duration (course_id, session_type, duration_minutes),
    CHECK (duration_minutes > 0 AND duration_minutes % 30 = 0),
    CHECK (required_sessions > 0)
) ENGINE=InnoDB;

CREATE TABLE teachers (
    teacher_id BIGINT PRIMARY KEY,
    teacher_name VARCHAR(160) NOT NULL,
    department VARCHAR(120) NOT NULL,
    designation VARCHAR(120) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    data_source VARCHAR(80) NOT NULL,
    UNIQUE KEY uq_teacher_name_department (teacher_name, department)
) ENGINE=InnoDB;

CREATE TABLE teacher_availability (
    availability_id BIGINT PRIMARY KEY,
    teacher_id BIGINT NOT NULL,
    day_of_week VARCHAR(12) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_teacher_availability_teacher FOREIGN KEY (teacher_id) REFERENCES teachers(teacher_id),
    UNIQUE KEY uq_teacher_availability (teacher_id, day_of_week, start_time, end_time),
    CHECK (start_time < end_time)
) ENGINE=InnoDB;

CREATE TABLE rooms (
    room_id BIGINT PRIMARY KEY,
    room_name VARCHAR(80) NOT NULL,
    room_type VARCHAR(40) NOT NULL,
    building VARCHAR(80) NOT NULL,
    equipment VARCHAR(300) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    data_source VARCHAR(80) NOT NULL,
    UNIQUE KEY uq_room_name_building (room_name, building)
) ENGINE=InnoDB;

CREATE TABLE room_availability (
    availability_id BIGINT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    day_of_week VARCHAR(12) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_room_availability_room FOREIGN KEY (room_id) REFERENCES rooms(room_id),
    UNIQUE KEY uq_room_availability (room_id, day_of_week, start_time, end_time),
    CHECK (start_time < end_time)
) ENGINE=InnoDB;

CREATE TABLE time_slots (
    time_slot_id BIGINT PRIMARY KEY,
    day_of_week VARCHAR(12) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    period_number TINYINT NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE KEY uq_time_slot_day_period (day_of_week, period_number),
    CHECK (start_time < end_time)
) ENGINE=InnoDB;

CREATE TABLE course_offerings (
    offering_id BIGINT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    section_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    room_id BIGINT NOT NULL,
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
    CONSTRAINT fk_offering_room FOREIGN KEY (room_id) REFERENCES rooms(room_id),
    CONSTRAINT fk_offering_requirement FOREIGN KEY (session_requirement_id)
        REFERENCES course_session_requirements(requirement_id),
    CONSTRAINT fk_offering_course_requirement
        FOREIGN KEY (course_id, session_requirement_id)
        REFERENCES course_session_requirements(course_id, requirement_id),
    UNIQUE KEY uq_offering_slot (section_id, class_group, session_requirement_id, day_of_week, start_time, room_id, teacher_id),
    UNIQUE KEY uq_offering_item_identity
        (offering_id, course_id, session_requirement_id),
    INDEX idx_offering_course_section (course_id, section_id, status),
    INDEX idx_offering_teacher_slot (teacher_id, day_of_week, start_time, end_time),
    INDEX idx_offering_room_slot (room_id, day_of_week, start_time, end_time),
    CHECK (start_time < end_time)
) ENGINE=InnoDB;

CREATE TABLE students (
    student_id BIGINT PRIMARY KEY,
    student_name VARCHAR(160) NOT NULL,
    registration_number VARCHAR(40) NOT NULL,
    program_id BIGINT NOT NULL,
    cohort_id BIGINT NOT NULL,
    semester_id BIGINT NOT NULL,
    section_id BIGINT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_student_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    CONSTRAINT fk_student_cohort FOREIGN KEY (cohort_id) REFERENCES cohorts(cohort_id),
    CONSTRAINT fk_student_semester FOREIGN KEY (semester_id) REFERENCES semesters(semester_id),
    CONSTRAINT fk_student_section FOREIGN KEY (section_id) REFERENCES sections(section_id),
    UNIQUE KEY uq_student_registration (registration_number)
) ENGINE=InnoDB;

CREATE TABLE timetables (
    timetable_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    student_id BIGINT NOT NULL,
    timetable_name VARCHAR(120) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modified_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    optimization_score DECIMAL(12,2) NOT NULL DEFAULT 0,
    active_status VARCHAR(20) NOT NULL DEFAULT 'SAVED',
    CONSTRAINT fk_timetable_student FOREIGN KEY (student_id) REFERENCES students(student_id),
    INDEX idx_timetable_student_status (student_id, active_status)
) ENGINE=InnoDB;

CREATE TABLE timetable_items (
    timetable_item_id BIGINT PRIMARY KEY AUTO_INCREMENT,
    timetable_id BIGINT NOT NULL,
    offering_id BIGINT NOT NULL,
    course_id BIGINT NOT NULL,
    session_requirement_id BIGINT NOT NULL,
    occurrence_index TINYINT NOT NULL,
    CONSTRAINT fk_item_timetable FOREIGN KEY (timetable_id) REFERENCES timetables(timetable_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_item_offering FOREIGN KEY (offering_id) REFERENCES course_offerings(offering_id),
    CONSTRAINT fk_item_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    CONSTRAINT fk_item_requirement FOREIGN KEY (session_requirement_id)
        REFERENCES course_session_requirements(requirement_id),
    CONSTRAINT fk_item_offering_course_requirement
        FOREIGN KEY (offering_id, course_id, session_requirement_id)
        REFERENCES course_offerings(offering_id, course_id, session_requirement_id),
    UNIQUE KEY uq_timetable_offering (timetable_id, offering_id),
    UNIQUE KEY uq_timetable_session_occurrence
        (timetable_id, course_id, session_requirement_id, occurrence_index),
    CHECK (occurrence_index > 0)
) ENGINE=InnoDB;

-- Programs
INSERT INTO programs VALUES
(1,'BS Computer Science','BS Computer Science','Computer Science',4,TRUE),
(2,'BS Software Engineering','BS Software Engineering','Computer Science',4,TRUE),
(3,'BS Artificial Intelligence','BS Artificial Intelligence','Computer Science',4,TRUE),
(4,'BS Data Science','BS Data Science','Computer Science',4,TRUE);

-- Schemes: verified official curriculum metadata, but the allocation data below is illustrative.
INSERT INTO academic_schemes VALUES
(1,'HEC Computer Science Curriculum 2025',1,'HEC-2025',2025,1,'HEC_REVISED_CURRICULUM',
 'https://www.hec.gov.pk/english/services/universities/RevisedCurricula/Documents/2025-2026/COMPUTER-SCIENCE.pdf',
 TRUE),
(2,'CUI BSCS Fall 2026',1,'FALL-2026',2026,1,'CUI_COURSE_CATALOG',
'https://cuonline.comsats.edu.pk/publicaccess/',TRUE),
(3,'CUI BSCS Fall 2025 (Illustrative)',1,'FA25',2025,1,
'ILLUSTRATIVE_SCHEME',NULL,FALSE),
(4,'CUI BSCS Spring 2025 (Illustrative)',1,'SP25',2025,1,
'ILLUSTRATIVE_SCHEME',NULL,FALSE);

INSERT INTO cohorts VALUES
(1,'HEC 2025 Cohort',1,1,'HEC-2025',2025,1),
(2,'CUI Fall 2026 Cohort',1,2,'FALL-2026',2026,1),
(3,'CUI FA25 Illustrative Cohort',1,3,'FA25',2025,1),
(4,'CUI SP25 Illustrative Cohort',1,4,'SP25',2025,1);

-- Eight semesters for each scheme
INSERT INTO semesters (semester_id,scheme_id,semester_number,semester_name) VALUES
(1,1,1,'Semester I'),(2,1,2,'Semester II'),(3,1,3,'Semester III'),(4,1,4,'Semester IV'),
(5,1,5,'Semester V'),(6,1,6,'Semester VI'),(7,1,7,'Semester VII'),(8,1,8,'Semester VIII'),
(9,2,1,'Semester I'),(10,2,2,'Semester II'),(11,2,3,'Semester III'),(12,2,4,'Semester IV'),
(13,2,5,'Semester V'),(14,2,6,'Semester VI'),(15,2,7,'Semester VII'),(16,2,8,'Semester VIII'),
(17,3,1,'Semester I'),(18,4,1,'Semester I');

INSERT INTO sections VALUES
(1,'BCS-1A',9,1,2,60,TRUE),
(2,'BCS-1B',9,1,2,60,TRUE),
(3,'FA25-BCS-1A',17,1,3,60,TRUE),
(4,'SP25-BCS-1A',18,1,4,60,TRUE);

INSERT INTO courses
(course_id,course_code,course_title,credit_hours,course_type,department,
 description,is_active,data_source) VALUES
(1,'CSC101','Applications of Information and Communication Technologies',3,'THEORY_LAB','Computer Science','ICT applications with practical work',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(2,'HUM104','Functional English',3,'THEORY','Humanities','Functional English',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(3,'MTH103','Exploring Quantitative Skills',3,'THEORY','Mathematics','Quantitative reasoning',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(4,'CSC103','Programming Fundamentals',4,'THEORY_LAB','Computer Science','Programming fundamentals with laboratory',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(5,'HUM112','Islamic Studies',2,'THEORY','Humanities','Islamic Studies',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(6,'CSC241','Object Oriented Programming',4,'THEORY_LAB','Computer Science','Object oriented programming',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(7,'EEE241','Digital Logic Design',4,'THEORY_LAB','Electrical and Computer Engineering','Digital logic design',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(8,'MTH231','Linear Algebra',3,'THEORY','Mathematics','Linear algebra',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(9,'CSC211','Data Structures',4,'THEORY_LAB','Computer Science','Data structures',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(10,'CSC270','Database Systems',4,'THEORY_LAB','Computer Science','Database systems',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(11,'CSC275','Computer Networks',3,'THEORY_LAB','Computer Science','Computer networks',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(12,'CSC291','Software Engineering',3,'THEORY','Computer Science','Software engineering',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(13,'CSC325','Computer Organization & Assembly Language',4,'THEORY_LAB','Computer Science','Computer organization',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(14,'MTH104','Calculus and Analytic Geometry',3,'THEORY','Mathematics','Calculus',TRUE,'ILLUSTRATIVE_COURSE_METADATA'),
(15,'CSC102','Discrete Structures',3,'THEORY','Computer Science','Discrete structures',TRUE,'ILLUSTRATIVE_COURSE_METADATA');

-- CUI Fall 2026 scheme mapping (selected semester 1 sample)
INSERT INTO scheme_courses VALUES
(2,1,9,'General Education',TRUE,''),
(2,2,9,'General Education',TRUE,''),
(2,3,9,'General Education',TRUE,''),
(2,4,9,'Computing Core',TRUE,''),
(2,5,9,'General Education',TRUE,''),
(2,6,10,'Computing Core',TRUE,'CSC103'),
(2,7,10,'Computing Core',TRUE,''),
(2,8,10,'Interdisciplinary',TRUE,''),
(2,9,11,'Computing Core',TRUE,'CSC103'),
(2,10,11,'Computing Core',TRUE,'CSC103'),
(2,11,11,'Computing Core',TRUE,''),
(2,12,12,'Computing Core',TRUE,''),
(2,13,12,'Computing Core',TRUE,'EEE241'),
(2,14,9,'Interdisciplinary',TRUE,''),
(2,15,11,'Interdisciplinary',TRUE,'');

-- Illustrative FA25 and SP25 schemes: these labels are for workflow
-- demonstration and are not official CUI allocations.
INSERT INTO scheme_courses VALUES
(3,1,17,'General Education',TRUE,''),
(3,2,17,'General Education',TRUE,''),
(3,3,17,'General Education',TRUE,''),
(3,4,17,'Computing Core',TRUE,''),
(3,5,17,'General Education',TRUE,''),
(4,1,18,'General Education',TRUE,''),
(4,2,18,'General Education',TRUE,''),
(4,3,18,'General Education',TRUE,''),
(4,4,18,'Computing Core',TRUE,''),
(4,5,18,'General Education',TRUE,'');

-- HEC 2025 semester-one mapping
INSERT INTO scheme_courses VALUES
(1,1,1,'General Education',TRUE,''),
(1,2,1,'General Education',TRUE,''),
(1,3,1,'General Education',TRUE,''),
(1,4,1,'Major',TRUE,''),
(1,14,1,'IDS - Mandatory',TRUE,'');

INSERT INTO course_session_requirements VALUES
(1,1,'THEORY',90,2,'CLASSROOM','Projector'),
(2,1,'LAB',180,1,'LABORATORY','Computer laboratory'),
(3,2,'THEORY',90,2,'CLASSROOM','Projector'),
(4,3,'THEORY',90,2,'CLASSROOM','Projector'),
(5,4,'THEORY',90,2,'CLASSROOM','Projector'),
(6,4,'LAB',180,1,'LABORATORY','Computer laboratory'),
(7,5,'THEORY',90,1,'CLASSROOM','Projector'),
(8,6,'THEORY',90,2,'CLASSROOM','Projector'),
(9,6,'LAB',180,1,'LABORATORY','Computer laboratory'),
(10,7,'THEORY',90,2,'CLASSROOM','Projector'),
(11,7,'LAB',180,1,'LABORATORY','Computer laboratory'),
(12,8,'THEORY',90,2,'CLASSROOM','Projector'),
(13,9,'THEORY',90,2,'CLASSROOM','Projector'),
(14,9,'LAB',180,1,'LABORATORY','Computer laboratory'),
(15,10,'THEORY',90,2,'CLASSROOM','Projector'),
(16,10,'LAB',180,1,'LABORATORY','Computer laboratory'),
(17,11,'THEORY',90,2,'CLASSROOM','Projector'),
(18,11,'LAB',180,1,'LABORATORY','Computer laboratory'),
(19,12,'THEORY',90,2,'CLASSROOM','Projector'),
(20,13,'THEORY',90,2,'CLASSROOM','Projector'),
(21,13,'LAB',180,1,'LABORATORY','Computer laboratory'),
(22,14,'THEORY',90,2,'CLASSROOM','Projector'),
(23,15,'THEORY',90,2,'CLASSROOM','Projector');

INSERT INTO teachers VALUES
(1,'Illustrative Teacher A','Computer Science','Assistant Professor',TRUE,'ILLUSTRATIVE_SAMPLE'),
(2,'Illustrative Teacher B','Humanities','Lecturer',TRUE,'ILLUSTRATIVE_SAMPLE'),
(3,'Illustrative Teacher C','Mathematics','Lecturer',TRUE,'ILLUSTRATIVE_SAMPLE'),
(4,'Illustrative Teacher D','Computer Science','Associate Professor',TRUE,'ILLUSTRATIVE_SAMPLE'),
(5,'Illustrative Teacher E','Computer Science','Lecturer',TRUE,'ILLUSTRATIVE_SAMPLE'),
(6,'Illustrative Teacher F','Computer Science','Assistant Professor',TRUE,'ILLUSTRATIVE_SAMPLE');

-- Availability for illustrative teachers
INSERT INTO teacher_availability (availability_id,teacher_id,day_of_week,start_time,end_time,is_available)
SELECT 1000 + (t.teacher_id - 1) * 5 + d.n,
       t.teacher_id,
       CASE d.n WHEN 1 THEN 'MONDAY' WHEN 2 THEN 'TUESDAY' WHEN 3 THEN 'WEDNESDAY'
                WHEN 4 THEN 'THURSDAY' ELSE 'FRIDAY' END,
       '09:00:00','18:00:00',TRUE
FROM teachers t
JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5) d;

INSERT INTO rooms VALUES
(1,'A-101','CLASSROOM','Academic Block A','Projector',TRUE,'ILLUSTRATIVE_SAMPLE'),
(2,'A-102','CLASSROOM','Academic Block A','Projector',TRUE,'ILLUSTRATIVE_SAMPLE'),
(3,'LAB-1','LABORATORY','Computer Block','Computers, Projector',TRUE,'ILLUSTRATIVE_SAMPLE'),
(4,'LAB-2','LABORATORY','Computer Block','Computers, Projector',TRUE,'ILLUSTRATIVE_SAMPLE');

INSERT INTO room_availability (availability_id,room_id,day_of_week,start_time,end_time,is_available)
SELECT 2000 + (r.room_id - 1) * 5 + d.n,
       r.room_id,
       CASE d.n WHEN 1 THEN 'MONDAY' WHEN 2 THEN 'TUESDAY' WHEN 3 THEN 'WEDNESDAY'
                WHEN 4 THEN 'THURSDAY' ELSE 'FRIDAY' END,
       '09:00:00','18:00:00',TRUE
FROM rooms r
JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5) d;

-- 30-minute time slots, Monday-Friday
INSERT INTO time_slots (time_slot_id,day_of_week,start_time,end_time,period_number,is_available)
SELECT (CASE d.n WHEN 1 THEN 0 WHEN 2 THEN 100 WHEN 3 THEN 200 WHEN 4 THEN 300 ELSE 400 END)
       + p.n,
       CASE d.n WHEN 1 THEN 'MONDAY' WHEN 2 THEN 'TUESDAY' WHEN 3 THEN 'WEDNESDAY'
                WHEN 4 THEN 'THURSDAY' ELSE 'FRIDAY' END,
       ADDTIME('09:00:00', SEC_TO_TIME((p.n - 1) * 1800)),
       ADDTIME('09:00:00', SEC_TO_TIME(p.n * 1800)),
       p.n,TRUE
FROM (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5) d
JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
      UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
      UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13
      UNION ALL SELECT 14 UNION ALL SELECT 15 UNION ALL SELECT 16 UNION ALL SELECT 17
      UNION ALL SELECT 18) p;

-- Illustrative, non-official offering allocations for BCS-1A.
-- The optimizer uses these as alternative existing offerings.
INSERT INTO course_offerings VALUES
(1,1,1,1,1,1,'MONDAY','09:00:00','10:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(2,1,1,1,1,1,'TUESDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(3,1,1,1,3,2,'WEDNESDAY','09:00:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(4,1,1,1,3,2,'THURSDAY','12:00:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(5,2,1,2,2,3,'MONDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(6,2,1,2,2,3,'TUESDAY','13:30:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(7,3,1,3,1,4,'MONDAY','12:00:00','13:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(8,3,1,3,1,4,'TUESDAY','15:00:00','16:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(9,4,1,4,1,5,'TUESDAY','09:00:00','10:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(10,4,1,4,1,5,'WEDNESDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(11,4,1,5,3,6,'WEDNESDAY','12:00:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(12,4,1,5,3,6,'THURSDAY','15:00:00','18:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(13,5,1,6,2,7,'MONDAY','13:30:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(14,5,1,6,2,7,'FRIDAY','15:00:00','16:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL','');

-- FA25 illustrative offerings. Course 1 uses one professor for both
-- theory classes and its laboratory; the same pattern is used for SP25.
INSERT INTO course_offerings VALUES
(20,1,3,1,1,1,'MONDAY','09:00:00','10:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(21,1,3,1,1,1,'TUESDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(22,1,3,1,3,2,'WEDNESDAY','09:00:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(23,2,3,2,2,3,'MONDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(24,2,3,2,2,3,'TUESDAY','13:30:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(25,3,3,3,1,4,'MONDAY','12:00:00','13:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(26,3,3,3,1,4,'TUESDAY','15:00:00','16:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(27,4,3,4,1,5,'TUESDAY','09:00:00','10:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(28,4,3,4,1,5,'WEDNESDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(29,4,3,5,3,6,'WEDNESDAY','12:00:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(30,5,3,6,2,7,'MONDAY','13:30:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL','');

INSERT INTO course_offerings VALUES
(31,1,4,1,1,1,'MONDAY','09:00:00','10:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(32,1,4,1,1,1,'THURSDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(33,1,4,1,3,2,'FRIDAY','09:00:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(34,2,4,2,2,3,'MONDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(35,2,4,2,2,3,'THURSDAY','13:30:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(36,3,4,3,1,4,'MONDAY','12:00:00','13:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(37,3,4,3,1,4,'THURSDAY','15:00:00','16:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(38,4,4,4,1,5,'TUESDAY','09:00:00','10:30:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(39,4,4,4,1,5,'WEDNESDAY','10:30:00','12:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(40,4,4,5,3,6,'WEDNESDAY','12:00:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(41,5,4,6,2,7,'MONDAY','13:30:00','15:00:00',1,'ACTIVE',FALSE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL','');

-- Locked illustrative allocations for BCS-1B. These are used to test global
-- teacher/room conflict detection and are deliberately not selectable for BCS-1A.
INSERT INTO course_offerings VALUES
(15,1,2,1,1,1,'MONDAY','09:00:00','10:30:00',1,'ACTIVE',TRUE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(16,2,2,2,2,3,'MONDAY','10:30:00','12:00:00',1,'ACTIVE',TRUE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(17,3,2,3,1,4,'MONDAY','12:00:00','13:30:00',1,'ACTIVE',TRUE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(18,4,2,4,1,5,'TUESDAY','09:00:00','10:30:00',1,'ACTIVE',TRUE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL',''),
(19,4,2,5,3,6,'WEDNESDAY','12:00:00','15:00:00',1,'ACTIVE',TRUE,'ILLUSTRATIVE_SAMPLE_NOT_OFFICIAL','');

INSERT INTO students VALUES
(1,'Sample Student','FA26-BCS-001',1,2,9,1,TRUE);

INSERT INTO timetables VALUES
(1,1,'Sample Saved Timetable','2026-12-10 00:00:00','2026-12-10 00:00:00',0,'SAVED');

INSERT INTO timetable_items VALUES
(1,1,1,1,1,1),
(2,1,2,1,1,2),
(3,1,3,1,2,1),
(4,1,5,2,3,1),
(5,1,6,2,3,2),
(6,1,7,3,4,1),
(7,1,8,3,4,2),
(8,1,9,4,5,1),
(9,1,10,4,5,2),
(10,1,11,4,6,1),
(11,1,13,5,7,1);
