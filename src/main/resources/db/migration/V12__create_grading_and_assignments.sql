CREATE TABLE grading_schemes (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    grading_system VARCHAR(30) NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID,
    CONSTRAINT uk_grading_scheme_name_tenant UNIQUE (tenant_id, name)
);

CREATE INDEX idx_grading_scheme_tenant ON grading_schemes (tenant_id);
CREATE INDEX idx_grading_scheme_default ON grading_schemes (tenant_id, is_default);

CREATE TABLE grading_levels (
    id UUID PRIMARY KEY,
    scheme_id UUID NOT NULL REFERENCES grading_schemes(id) ON DELETE CASCADE,
    tenant_id UUID NOT NULL,
    label VARCHAR(100) NOT NULL,
    min_percentage NUMERIC(5,2) NOT NULL,
    max_percentage NUMERIC(5,2) NOT NULL,
    sort_order INTEGER NOT NULL,
    description TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID,
    CONSTRAINT uk_grading_level_scheme_sort UNIQUE (scheme_id, sort_order)
);

CREATE INDEX idx_grading_level_scheme ON grading_levels (scheme_id, tenant_id);
CREATE INDEX idx_grading_level_tenant ON grading_levels (tenant_id);

CREATE TABLE assignments (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    staff_id UUID NOT NULL REFERENCES staff(id),
    class_id UUID NOT NULL REFERENCES school_classes(id),
    subject_id UUID NOT NULL REFERENCES subjects(id),
    academic_term_id UUID NOT NULL REFERENCES academic_terms(id),
    title VARCHAR(255) NOT NULL,
    description TEXT,
    instructions TEXT,
    assignment_type VARCHAR(20) NOT NULL,
    max_score INTEGER NOT NULL DEFAULT 100,
    due_date TIMESTAMP WITH TIME ZONE NOT NULL,
    posted_at TIMESTAMP WITH TIME ZONE,
    closed_at TIMESTAMP WITH TIME ZONE,
    archived_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID
);

CREATE INDEX idx_assignment_tenant ON assignments (tenant_id);
CREATE INDEX idx_assignment_class_term ON assignments (class_id, academic_term_id);
CREATE INDEX idx_assignment_staff ON assignments (staff_id);
CREATE INDEX idx_assignment_status ON assignments (tenant_id, status);

CREATE TABLE assignment_attachments (
    id VARCHAR(255) PRIMARY KEY,
    assignment_id UUID NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    tenant_id UUID NOT NULL,
    url TEXT NOT NULL,
    path TEXT NOT NULL,
    mime_type VARCHAR(150) NOT NULL,
    size BIGINT NOT NULL,
    original_filename VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID
);

CREATE INDEX idx_assignment_attachment_assignment ON assignment_attachments (assignment_id, tenant_id);

CREATE TABLE assignment_submissions (
    id UUID PRIMARY KEY,
    assignment_id UUID NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    tenant_id UUID NOT NULL,
    student_id UUID NOT NULL REFERENCES students(id),
    submission_status VARCHAR(20) NOT NULL,
    submission_type VARCHAR(20),
    text_content TEXT,
    submitted_at TIMESTAMP WITH TIME ZONE,
    is_late BOOLEAN NOT NULL DEFAULT FALSE,
    score INTEGER,
    grade_label VARCHAR(120),
    feedback TEXT,
    graded_at TIMESTAMP WITH TIME ZONE,
    graded_by UUID REFERENCES staff(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID,
    CONSTRAINT uk_assignment_submission_student UNIQUE (assignment_id, student_id, tenant_id)
);

CREATE INDEX idx_submission_assignment ON assignment_submissions (assignment_id, tenant_id);
CREATE INDEX idx_submission_student ON assignment_submissions (student_id, tenant_id);
CREATE INDEX idx_submission_status ON assignment_submissions (tenant_id, submission_status);

CREATE TABLE submission_attachments (
    id VARCHAR(255) PRIMARY KEY,
    submission_id UUID NOT NULL REFERENCES assignment_submissions(id) ON DELETE CASCADE,
    tenant_id UUID NOT NULL,
    url TEXT NOT NULL,
    path TEXT NOT NULL,
    mime_type VARCHAR(150) NOT NULL,
    size BIGINT NOT NULL,
    original_filename VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID
);

CREATE INDEX idx_submission_attachment_submission ON submission_attachments (submission_id, tenant_id);
