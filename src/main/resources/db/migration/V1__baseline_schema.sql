-- V1__baseline_schema.sql
-- Schema that existed before V7, so the migration set can bootstrap an empty database.
-- Generated from the JPA model (Hibernate create on PostgreSQL 16, pg_dump --schema-only),
-- then trimmed: tables created by V7-V20 are excluded, and the schools/school_profiles
-- "version" columns are left to V17. V2-V6 were never committed; the gap is intentional.
--
-- Existing databases that already have these tables must not run this script: they are
-- baselined instead (spring.flyway.baseline-on-migrate / baseline-version).

CREATE TABLE academic_terms (
    end_date date NOT NULL,
    is_current boolean NOT NULL,
    start_date date NOT NULL,
    term_number integer NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    version bigint,
    academic_year_id uuid NOT NULL,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    name character varying(50) NOT NULL
);

CREATE TABLE academic_years (
    end_date date NOT NULL,
    is_current boolean NOT NULL,
    start_date date NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    version bigint,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    name character varying(20) NOT NULL
);

CREATE TABLE audit_logs (
    created_at timestamp(6) without time zone NOT NULL,
    entity_id uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    user_id uuid,
    action character varying(30) NOT NULL,
    ip_address character varying(45),
    entity_type character varying(50),
    details text,
    user_agent text,
    CONSTRAINT audit_logs_action_check CHECK (((action)::text = ANY ((ARRAY['CREATE'::character varying, 'UPDATE'::character varying, 'DELETE'::character varying, 'READ'::character varying, 'LOGIN'::character varying, 'LOGOUT'::character varying, 'ACCESS_DENIED'::character varying, 'ACADEMIC_SETUP'::character varying, 'ENROLLMENT'::character varying, 'EMPLOYMENT_CHANGE'::character varying, 'BULK_IMPORT'::character varying, 'TEMPLATE_DOWNLOAD'::character varying, 'PAYMENT_REVERSAL'::character varying, 'TENANT_SECRET'::character varying])::text[])))
);

CREATE TABLE branches (
    is_main_branch boolean NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    branch_admin_id uuid,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    code character varying(20) NOT NULL,
    phone character varying(20),
    status character varying(20) NOT NULL,
    email character varying(100),
    address text,
    name character varying(255) NOT NULL,
    CONSTRAINT branches_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);

CREATE TABLE guardians (
    is_fee_payer boolean,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    user_id uuid NOT NULL,
    phone character varying(20) NOT NULL,
    relationship_type character varying(20) NOT NULL,
    email character varying(100),
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    CONSTRAINT guardians_relationship_type_check CHECK (((relationship_type)::text = ANY ((ARRAY['FATHER'::character varying, 'MOTHER'::character varying, 'UNCLE'::character varying, 'AUNT'::character varying, 'GUARDIAN'::character varying, 'GRANDPARENT'::character varying, 'SIBLING'::character varying, 'OTHER'::character varying])::text[])))
);

CREATE TABLE import_batch_outcomes (
    row_number integer NOT NULL,
    id uuid NOT NULL,
    job_id uuid NOT NULL,
    identifier character varying(255),
    message text,
    raw_value text,
    status character varying(255)
);

CREATE TABLE platform_admins (
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    updated_by uuid,
    phone character varying(20),
    status character varying(20) NOT NULL,
    email character varying(100) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    username character varying(100) NOT NULL,
    hashed_password character varying(255) NOT NULL,
    CONSTRAINT platform_admins_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'SUSPENDED'::character varying, 'PENDING_VERIFICATION'::character varying])::text[])))
);

CREATE TABLE refresh_tokens (
    revoked boolean NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    expires_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    user_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    device_info character varying(255)
);

CREATE TABLE school_classes (
    max_capacity integer,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    academic_year_id uuid NOT NULL,
    branch_id uuid,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    status character varying(20) NOT NULL,
    grade_level character varying(50),
    stream_name character varying(50),
    name character varying(100) NOT NULL,
    CONSTRAINT school_classes_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'ARCHIVED'::character varying])::text[])))
);

CREATE TABLE school_profiles (
    average_class_size integer,
    end_time time(6) without time zone,
    established_year integer,
    lunch_end_time time(6) without time zone,
    lunch_start_time time(6) without time zone,
    max_class_size integer,
    start_time time(6) without time zone,
    student_teacher_ratio integer,
    total_capacity integer,
    use_system_learning_areas boolean NOT NULL,
    school_id uuid NOT NULL,
    curriculum_type character varying(20),
    gender_policy character varying(20),
    school_code character varying(20),
    school_type character varying(30),
    school_days character varying(50),
    logo_url character varying(255),
    mission text,
    motto character varying(255),
    vision text,
    website character varying(255),
    brand_colors jsonb,
    communication jsonb,
    facilities jsonb,
    grades_offered jsonb,
    policies jsonb,
    stream_names jsonb,
    technology jsonb,
    CONSTRAINT school_profiles_curriculum_type_check CHECK (((curriculum_type)::text = ANY ((ARRAY['CBC'::character varying, 'IGCSE'::character varying])::text[]))),
    CONSTRAINT school_profiles_gender_policy_check CHECK (((gender_policy)::text = ANY ((ARRAY['CO_EDUCATIONAL'::character varying, 'BOYS_ONLY'::character varying, 'GIRLS_ONLY'::character varying])::text[]))),
    CONSTRAINT school_profiles_school_type_check CHECK (((school_type)::text = ANY ((ARRAY['PRIVATE_DAY'::character varying, 'PUBLIC'::character varying, 'BOARDING'::character varying])::text[])))
);

CREATE TABLE schools (
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    provisioned_by uuid,
    updated_by uuid,
    phone character varying(20),
    plan character varying(20),
    status character varying(30),
    subdomain_prefix character varying(50),
    custom_domain character varying(100),
    email character varying(100),
    address text,
    name character varying(255) NOT NULL,
    CONSTRAINT schools_plan_check CHECK (((plan)::text = ANY ((ARRAY['BASIC'::character varying, 'PROFESSIONAL'::character varying])::text[]))),
    CONSTRAINT schools_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUSPENDED'::character varying, 'DEACTIVATED'::character varying])::text[])))
);

CREATE TABLE staff (
    hire_date date NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    subject_group_id uuid,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    user_id uuid NOT NULL,
    employment_status character varying(20),
    phone character varying(20),
    employee_number character varying(50) NOT NULL,
    email character varying(100),
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    qualification character varying(255),
    specialization text,
    CONSTRAINT staff_employment_status_check CHECK (((employment_status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'ON_LEAVE'::character varying, 'SUSPENDED'::character varying, 'TERMINATED'::character varying])::text[])))
);

CREATE TABLE student_guardians (
    is_emergency_contact boolean,
    is_primary_contact boolean,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    guardian_id uuid NOT NULL,
    id uuid NOT NULL,
    student_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    relationship_type character varying(20) NOT NULL,
    CONSTRAINT student_guardians_relationship_type_check CHECK (((relationship_type)::text = ANY ((ARRAY['FATHER'::character varying, 'MOTHER'::character varying, 'UNCLE'::character varying, 'AUNT'::character varying, 'GUARDIAN'::character varying, 'GRANDPARENT'::character varying, 'SIBLING'::character varying, 'OTHER'::character varying])::text[])))
);

CREATE TABLE students (
    addmission_date date NOT NULL,
    date_of_birth date,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    gender character varying(10),
    created_by uuid,
    current_class_id uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    user_id uuid NOT NULL,
    current_status character varying(20),
    admission_number character varying(50) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    medical_conditions text,
    photo_url text,
    CONSTRAINT students_current_status_check CHECK (((current_status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'TRANSFERRED'::character varying, 'GRADUATED'::character varying, 'EXPELLED'::character varying])::text[]))),
    CONSTRAINT students_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying, 'OTHER'::character varying])::text[])))
);

CREATE TABLE subject_categories (
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    status character varying(20) NOT NULL,
    name character varying(50) NOT NULL,
    description text,
    CONSTRAINT subject_categories_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'ARCHIVED'::character varying])::text[])))
);

CREATE TABLE subject_groups (
    is_active boolean NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    hod_staff_id uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    name character varying(100) NOT NULL,
    description text
);

CREATE TABLE subjects (
    max_score integer,
    pass_mark integer,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    subject_category_id uuid,
    subject_group_id uuid,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    code character varying(20),
    status character varying(20) NOT NULL,
    name character varying(100) NOT NULL,
    CONSTRAINT subjects_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'ARCHIVED'::character varying])::text[])))
);

CREATE TABLE subscriptions (
    is_active boolean,
    created_at timestamp(6) without time zone NOT NULL,
    end_date timestamp(6) without time zone,
    start_date timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    status character varying(20),
    plan_type character varying(50) NOT NULL,
    features jsonb,
    CONSTRAINT subscriptions_plan_type_check CHECK (((plan_type)::text = ANY ((ARRAY['BASIC'::character varying, 'PROFESSIONAL'::character varying])::text[]))),
    CONSTRAINT subscriptions_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'EXPIRED'::character varying, 'SUSPENDED'::character varying, 'CANCELLED'::character varying])::text[])))
);

CREATE TABLE teacher_assignments (
    is_class_teacher boolean NOT NULL,
    lessons_per_week integer,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    academic_term_id uuid NOT NULL,
    class_id uuid NOT NULL,
    created_by uuid,
    id uuid NOT NULL,
    staff_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    status character varying(20) NOT NULL,
    CONSTRAINT teacher_assignments_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);

CREATE TABLE users (
    must_change_password boolean,
    created_at timestamp(6) without time zone NOT NULL,
    updated_at timestamp(6) without time zone,
    branch_id uuid,
    created_by uuid,
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    updated_by uuid,
    access_scope character varying(20),
    phone character varying(20),
    status character varying(20),
    user_type character varying(20) NOT NULL,
    email character varying(100) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    username character varying(100) NOT NULL,
    avatar_url text,
    hashed_password character varying(255) NOT NULL,
    CONSTRAINT users_access_scope_check CHECK (((access_scope)::text = ANY ((ARRAY['BRANCH'::character varying, 'SCHOOL'::character varying, 'SYSTEM'::character varying, 'PLATFORM'::character varying])::text[]))),
    CONSTRAINT users_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'SUSPENDED'::character varying, 'PENDING_VERIFICATION'::character varying])::text[]))),
    CONSTRAINT users_user_type_check CHECK (((user_type)::text = ANY ((ARRAY['PUBLIC'::character varying, 'STAFF'::character varying, 'PARENT'::character varying, 'STUDENT'::character varying, 'ADMIN'::character varying, 'PLATFORM_ADMIN'::character varying])::text[])))
);

ALTER TABLE ONLY academic_terms
    ADD CONSTRAINT academic_terms_pkey PRIMARY KEY (id);

ALTER TABLE ONLY academic_years
    ADD CONSTRAINT academic_years_pkey PRIMARY KEY (id);

ALTER TABLE ONLY audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);

ALTER TABLE ONLY branches
    ADD CONSTRAINT branches_pkey PRIMARY KEY (id);

ALTER TABLE ONLY guardians
    ADD CONSTRAINT guardians_pkey PRIMARY KEY (id);

ALTER TABLE ONLY staff
    ADD CONSTRAINT idx_staff_employee_number UNIQUE (employee_number, tenant_id);

ALTER TABLE ONLY students
    ADD CONSTRAINT idx_student_admission UNIQUE (admission_number, tenant_id);

ALTER TABLE ONLY branches
    ADD CONSTRAINT idx_tenant_code UNIQUE (tenant_id, code);

ALTER TABLE ONLY import_batch_outcomes
    ADD CONSTRAINT import_batch_outcomes_pkey PRIMARY KEY (id);

ALTER TABLE ONLY platform_admins
    ADD CONSTRAINT platform_admins_email_key UNIQUE (email);

ALTER TABLE ONLY platform_admins
    ADD CONSTRAINT platform_admins_pkey PRIMARY KEY (id);

ALTER TABLE ONLY platform_admins
    ADD CONSTRAINT platform_admins_username_key UNIQUE (username);

ALTER TABLE ONLY refresh_tokens
    ADD CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id);

ALTER TABLE ONLY refresh_tokens
    ADD CONSTRAINT refresh_tokens_token_hash_key UNIQUE (token_hash);

ALTER TABLE ONLY school_classes
    ADD CONSTRAINT school_classes_pkey PRIMARY KEY (id);

ALTER TABLE ONLY school_profiles
    ADD CONSTRAINT school_profiles_pkey PRIMARY KEY (school_id);

ALTER TABLE ONLY schools
    ADD CONSTRAINT schools_custom_domain_key UNIQUE (custom_domain);

ALTER TABLE ONLY schools
    ADD CONSTRAINT schools_pkey PRIMARY KEY (id);

ALTER TABLE ONLY schools
    ADD CONSTRAINT schools_subdomain_prefix_key UNIQUE (subdomain_prefix);

ALTER TABLE ONLY staff
    ADD CONSTRAINT staff_employee_number_key UNIQUE (employee_number);

ALTER TABLE ONLY staff
    ADD CONSTRAINT staff_pkey PRIMARY KEY (id);

ALTER TABLE ONLY student_guardians
    ADD CONSTRAINT student_guardians_pkey PRIMARY KEY (id);

ALTER TABLE ONLY students
    ADD CONSTRAINT students_pkey PRIMARY KEY (id);

ALTER TABLE ONLY subject_categories
    ADD CONSTRAINT subject_categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY subject_groups
    ADD CONSTRAINT subject_groups_pkey PRIMARY KEY (id);

ALTER TABLE ONLY subjects
    ADD CONSTRAINT subjects_pkey PRIMARY KEY (id);

ALTER TABLE ONLY subscriptions
    ADD CONSTRAINT subscriptions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY teacher_assignments
    ADD CONSTRAINT teacher_assignments_pkey PRIMARY KEY (id);

ALTER TABLE ONLY student_guardians
    ADD CONSTRAINT uk_student_guardian UNIQUE (student_id, guardian_id);

ALTER TABLE ONLY subjects
    ADD CONSTRAINT uk_subject_code_tenant UNIQUE (code, tenant_id);

ALTER TABLE ONLY teacher_assignments
    ADD CONSTRAINT uk_teacher_assignment UNIQUE (staff_id, class_id, subject_id, academic_term_id, tenant_id);

ALTER TABLE ONLY users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);

CREATE INDEX idex_tenant_id ON users USING btree (tenant_id);

CREATE INDEX idx_academic_term_current ON academic_terms USING btree (tenant_id, is_current);

CREATE INDEX idx_academic_term_tenant ON academic_terms USING btree (tenant_id);

CREATE INDEX idx_academic_term_year ON academic_terms USING btree (academic_year_id);

CREATE INDEX idx_academic_year_current ON academic_years USING btree (tenant_id, is_current);

CREATE INDEX idx_academic_year_tenant ON academic_years USING btree (tenant_id);

CREATE INDEX idx_audit_created ON audit_logs USING btree (created_at);

CREATE INDEX idx_audit_entity ON audit_logs USING btree (entity_type, entity_id);

CREATE INDEX idx_audit_tenant ON audit_logs USING btree (tenant_id);

CREATE INDEX idx_audit_user ON audit_logs USING btree (user_id);

CREATE INDEX idx_batch_outcome_job_id ON import_batch_outcomes USING btree (job_id);

CREATE INDEX idx_branch_id ON users USING btree (branch_id);

CREATE INDEX idx_branches_tenant_id ON branches USING btree (tenant_id);

CREATE INDEX idx_custom_domain ON schools USING btree (custom_domain);

CREATE INDEX idx_email ON users USING btree (email);

CREATE INDEX idx_guardians_tenant_id ON guardians USING btree (tenant_id);

CREATE INDEX idx_is_active ON subscriptions USING btree (is_active);

CREATE INDEX idx_plan ON schools USING btree (plan);

CREATE INDEX idx_plan_type ON subscriptions USING btree (plan_type);

CREATE INDEX idx_refresh_token_expiry ON refresh_tokens USING btree (expires_at);

CREATE INDEX idx_refresh_token_user ON refresh_tokens USING btree (user_id, tenant_id);

CREATE INDEX idx_school_class_branch ON school_classes USING btree (branch_id);

CREATE INDEX idx_school_class_tenant ON school_classes USING btree (tenant_id);

CREATE INDEX idx_school_class_year ON school_classes USING btree (academic_year_id);

CREATE INDEX idx_school_status ON schools USING btree (status);

CREATE INDEX idx_staff_subject_group ON staff USING btree (subject_group_id);

CREATE INDEX idx_staff_tenant_id ON staff USING btree (tenant_id);

CREATE INDEX idx_staff_user_id ON staff USING btree (user_id);

CREATE INDEX idx_student_class ON students USING btree (current_class_id);

CREATE INDEX idx_student_guardian_guardian ON student_guardians USING btree (guardian_id);

CREATE INDEX idx_student_guardian_student ON student_guardians USING btree (student_id);

CREATE INDEX idx_student_guardian_tenant ON student_guardians USING btree (tenant_id);

CREATE INDEX idx_student_tenant_id ON students USING btree (tenant_id);

CREATE INDEX idx_student_user_id ON students USING btree (user_id);

CREATE INDEX idx_subdomain_prefix ON schools USING btree (subdomain_prefix);

CREATE INDEX idx_subject_category ON subjects USING btree (subject_category_id);

CREATE INDEX idx_subject_category_tenant ON subject_categories USING btree (tenant_id);

CREATE INDEX idx_subject_group ON subjects USING btree (subject_group_id);

CREATE INDEX idx_subject_group_hod ON subject_groups USING btree (hod_staff_id);

CREATE INDEX idx_subject_group_tenant ON subject_groups USING btree (tenant_id);

CREATE INDEX idx_subject_tenant ON subjects USING btree (tenant_id);

CREATE INDEX idx_subscriptions_tenant_id ON subscriptions USING btree (tenant_id);

CREATE INDEX idx_teacher_assignment_class ON teacher_assignments USING btree (class_id);

CREATE INDEX idx_teacher_assignment_staff ON teacher_assignments USING btree (staff_id);

CREATE INDEX idx_teacher_assignment_tenant ON teacher_assignments USING btree (tenant_id);

CREATE INDEX idx_teacher_assignment_term ON teacher_assignments USING btree (academic_term_id);

CREATE INDEX idx_tenant_branch ON users USING btree (tenant_id, branch_id);

CREATE INDEX idx_user_id ON guardians USING btree (user_id);

CREATE INDEX idx_user_type ON users USING btree (user_type);

CREATE INDEX idx_username ON users USING btree (username);

ALTER TABLE ONLY school_profiles
    ADD CONSTRAINT fkmt1t5b14vm8v4qqbkya0xag18 FOREIGN KEY (school_id) REFERENCES schools(id);
