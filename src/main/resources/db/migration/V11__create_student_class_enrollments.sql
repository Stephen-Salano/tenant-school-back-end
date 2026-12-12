-- Create Student Class Enrollments junction table
-- Implements Phase 0.1 of SM5 (Assignments & Grading)
-- tracks student membership in classes for many-to-many relationship support

CREATE TABLE student_class_enrollments (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    student_id UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    class_id UUID NOT NULL REFERENCES school_classes(id) ON DELETE CASCADE,
    academic_year_id UUID REFERENCES academic_years(id) ON DELETE SET NULL,
    enrolled_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE,
    created_by UUID,
    updated_by UUID
);

-- Indices for performance
CREATE INDEX idx_enrollment_tenant ON student_class_enrollments(tenant_id);
CREATE INDEX idx_enrollment_class_tenant ON student_class_enrollments(class_id, tenant_id);
CREATE INDEX idx_enrollment_student_tenant ON student_class_enrollments(student_id, tenant_id);

-- Unique constraint: a student can only be enrolled in a specific class once within a tenant
ALTER TABLE student_class_enrollments 
ADD CONSTRAINT uk_student_class_enrollment UNIQUE (student_id, class_id, tenant_id);

-- Backfill from existing student data
-- We use gen_random_uuid() for IDs. 
-- We assume current_class_id on students table is the source of truth for current enrollment.
INSERT INTO student_class_enrollments (
    id, tenant_id, student_id, class_id, academic_year_id, enrolled_at, is_active, created_at
)
SELECT 
    gen_random_uuid(), 
    tenant_id, 
    id, 
    current_class_id, 
    (SELECT academic_year_id FROM school_classes WHERE id = students.current_class_id),
    addmission_date, -- column name as mapped by Student.admissionDate
    TRUE, 
    NOW()
FROM students 
WHERE current_class_id IS NOT NULL;
