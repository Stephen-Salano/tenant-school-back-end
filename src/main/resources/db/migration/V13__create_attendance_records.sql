CREATE TABLE attendance_records (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    class_id UUID NOT NULL REFERENCES school_classes(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    date DATE NOT NULL,
    status VARCHAR(20) NOT NULL,
    marked_by UUID NOT NULL REFERENCES users(id),
    academic_term_id UUID NOT NULL REFERENCES academic_terms(id),
    idempotency_key VARCHAR(120) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID,
    CONSTRAINT uk_attendance_tenant_class_student_date UNIQUE (tenant_id, class_id, student_id, date)
);

CREATE INDEX idx_attendance_tenant ON attendance_records (tenant_id);
CREATE INDEX idx_attendance_class_date ON attendance_records (tenant_id, class_id, date);
CREATE INDEX idx_attendance_student_date ON attendance_records (tenant_id, student_id, date);
CREATE INDEX idx_attendance_term ON attendance_records (tenant_id, academic_term_id);
CREATE INDEX idx_attendance_idempotency ON attendance_records (tenant_id, idempotency_key);
