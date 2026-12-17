-- Creates the university_timetable database with empty tables.
-- Running it again deletes the old database first. Then load data.sql.

DROP DATABASE IF EXISTS university_timetable;
CREATE DATABASE university_timetable;

USE university_timetable;

-- A degree program, e.g. BS Computer Science.
CREATE TABLE programs(
    program_id int primary key,
    program_name varchar(120) not null,
    UNIQUE KEY uq_program_name (program_name)
);

-- One intake (batch) of students, e.g. FA24 = admitted in Fall 2024,
-- and the semester those students are in now.
CREATE TABLE intakes(
    intake_id int primary key,
    program_id int not null,
    intake_name varchar(10) not null,
    intake_year int not null,
    current_semester int not null,
    CONSTRAINT fk_intake_program FOREIGN KEY (program_id) REFERENCES programs(program_id),
    UNIQUE KEY uq_intake_name (program_id, intake_name),
    CHECK (current_semester BETWEEN 1 AND 8)
);

CREATE TABLE courses(
    course_id int primary key,
    course_code varchar(20) not null,
    course_title varchar(180) not null,
    credit_hours int not null,
    UNIQUE KEY uq_course_code (course_code)
);

-- Which courses an intake studies, and in which semester.
CREATE TABLE curriculum(
    intake_id int not null,
    course_id int not null,
    semester_number int not null,
    is_compulsory boolean not null,
    PRIMARY KEY (intake_id, course_id),
    CONSTRAINT fk_curriculum_intake FOREIGN KEY (intake_id) REFERENCES intakes(intake_id),
    CONSTRAINT fk_curriculum_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    CHECK (semester_number BETWEEN 1 AND 8)
);

-- The lab and theory parts of a course: how long one class lasts and how
-- many classes a week a student attends.
CREATE TABLE lab_theory(
    lab_theory_id int primary key,
    course_id int not null,
    session_type varchar(10) not null,
    duration_minutes int not null,
    sessions_per_week int not null,
    CONSTRAINT fk_lab_theory_course FOREIGN KEY (course_id) REFERENCES courses(course_id),
    UNIQUE KEY uq_lab_theory_course_type (course_id, session_type),
    CHECK (session_type IN ('LAB', 'THEORY')),
    CHECK (duration_minutes > 0 AND duration_minutes % 30 = 0),
    CHECK (sessions_per_week > 0)
);

CREATE TABLE teachers(
    teacher_id int primary key,
    teacher_name varchar(160) not null,
    UNIQUE KEY uq_teacher_name (teacher_name)
);

-- One class in the university timetable: a lab or theory class of a course,
-- taught to one section of an intake at a fixed day and time.
-- section_name is a plain label (e.g. 'FA24-BCS-A', or 'FA23-BCS-A G1' for an
-- elective group); a student takes every class of a course from one section.
CREATE TABLE timetable_slots(
    slot_id int primary key,
    lab_theory_id int not null,
    teacher_id int not null,
    intake_id int not null,
    section_name varchar(40) not null,
    day_of_week varchar(12) not null,
    start_time time not null,
    end_time time not null,
    CONSTRAINT fk_slot_lab_theory FOREIGN KEY (lab_theory_id) REFERENCES lab_theory(lab_theory_id),
    CONSTRAINT fk_slot_teacher FOREIGN KEY (teacher_id) REFERENCES teachers(teacher_id),
    CONSTRAINT fk_slot_intake FOREIGN KEY (intake_id) REFERENCES intakes(intake_id),
    UNIQUE KEY uq_slot (section_name, lab_theory_id, day_of_week, start_time),
    INDEX idx_slot_teacher_time (teacher_id, day_of_week, start_time, end_time),
    CHECK (day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY')),
    CHECK (start_time < end_time)
);
