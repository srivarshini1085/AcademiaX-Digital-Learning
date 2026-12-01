CREATE TABLE categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    description VARCHAR(1000),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_category_name UNIQUE (name)
);

INSERT INTO categories (name, description, created_at)
SELECT DISTINCT department, department, CURRENT_TIMESTAMP(6)
FROM courses;

ALTER TABLE courses ADD COLUMN category_id BIGINT;

UPDATE courses c
SET category_id = (
    SELECT cat.id FROM categories cat WHERE cat.name = c.department
);

ALTER TABLE courses
    ADD CONSTRAINT fk_course_category
    FOREIGN KEY (category_id) REFERENCES categories (id);

CREATE INDEX idx_course_category_id ON courses (category_id);

CREATE TABLE course_modules (
    id BIGINT NOT NULL AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description VARCHAR(2000),
    position_index INT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_module_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE CASCADE
);

CREATE INDEX idx_module_course_position ON course_modules (course_id, position_index);

CREATE TABLE lessons (
    id BIGINT NOT NULL AUTO_INCREMENT,
    module_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    content TEXT,
    position_index INT NOT NULL,
    duration_minutes INT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_lesson_module FOREIGN KEY (module_id) REFERENCES course_modules (id) ON DELETE CASCADE
);

CREATE INDEX idx_lesson_module_position ON lessons (module_id, position_index);
