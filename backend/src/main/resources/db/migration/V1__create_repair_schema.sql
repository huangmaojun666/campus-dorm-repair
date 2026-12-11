CREATE TABLE business_account (
    id uuid PRIMARY KEY,
    login_id varchar(128) NOT NULL UNIQUE CHECK (btrim(login_id) <> ''),
    password_hash varchar(255) NOT NULL,
    role varchar(24) NOT NULL CHECK (role IN ('STUDENT', 'DORM_ADMIN', 'REPAIR_WORKER')),
    enabled boolean NOT NULL DEFAULT true,
    email varchar(254)
);

CREATE TABLE building (
    id uuid PRIMARY KEY,
    name varchar(128) NOT NULL CHECK (btrim(name) <> '')
);

CREATE TABLE managed_building (
    admin_id uuid NOT NULL REFERENCES business_account(id),
    building_id uuid NOT NULL REFERENCES building(id),
    PRIMARY KEY (admin_id, building_id)
);

CREATE TABLE repair_location (
    id uuid PRIMARY KEY,
    building_id uuid NOT NULL REFERENCES building(id),
    location_number varchar(64) NOT NULL CHECK (btrim(location_number) <> ''),
    location_type varchar(16) NOT NULL CHECK (location_type IN ('ROOM', 'PUBLIC_AREA')),
    enabled boolean NOT NULL DEFAULT true,
    UNIQUE (building_id, location_type, location_number)
);

CREATE TABLE work_order (
    order_no varchar(64) PRIMARY KEY,
    reporter_id uuid NOT NULL REFERENCES business_account(id),
    recorded_by uuid REFERENCES business_account(id),
    location_id uuid NOT NULL REFERENCES repair_location(id),
    building_name_at_report varchar(128) NOT NULL,
    location_number_at_report varchar(64) NOT NULL,
    location_type_at_report varchar(16) NOT NULL CHECK (location_type_at_report IN ('ROOM', 'PUBLIC_AREA')),
    category varchar(64),
    description text NOT NULL CHECK (btrim(description) <> ''),
    status varchar(32) NOT NULL CHECK (status IN (
        'PENDING_INTAKE', 'PENDING_SUPPLEMENT', 'INTAKE_ACCEPTED', 'TRANSFERRED', 'SCHEDULED',
        'IN_REPAIR', 'PENDING_ACCEPTANCE', 'PENDING_REWORK', 'CLOSED', 'LINKED'
    )),
    source varchar(16) NOT NULL CHECK (source IN ('SELF_SERVICE', 'GROUP_CHAT', 'OFFLINE')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    submission_key varchar(128),
    main_order_no varchar(64) REFERENCES work_order(order_no),
    original_order_no varchar(64) REFERENCES work_order(order_no),
    UNIQUE (reporter_id, submission_key),
    CHECK (main_order_no IS NULL OR main_order_no <> order_no),
    CHECK (original_order_no IS NULL OR original_order_no <> order_no),
    CHECK ((status = 'LINKED') = (main_order_no IS NOT NULL)),
    CHECK (
        (source = 'SELF_SERVICE' AND recorded_by IS NULL AND submission_key IS NOT NULL
            AND btrim(submission_key) <> '' AND category IS NOT NULL AND btrim(category) <> '')
        OR (source IN ('GROUP_CHAT', 'OFFLINE') AND recorded_by IS NOT NULL)
    )
);

CREATE INDEX work_order_reporter_updated_idx ON work_order (reporter_id, updated_at DESC);
CREATE INDEX work_order_location_status_idx ON work_order (location_id, status);
CREATE INDEX work_order_main_idx ON work_order (main_order_no) WHERE main_order_no IS NOT NULL;

CREATE TABLE repair_round (
    id uuid PRIMARY KEY,
    order_no varchar(64) NOT NULL REFERENCES work_order(order_no),
    round_no integer NOT NULL CHECK (round_no > 0),
    dispatch_path varchar(16) CHECK (dispatch_path IN ('INTERNAL', 'EXTERNAL')),
    started_by uuid REFERENCES business_account(id),
    started_at timestamptz,
    repair_result text,
    completed_at timestamptz,
    pending_acceptance_since timestamptz,
    UNIQUE (order_no, round_no),
    UNIQUE (id, order_no),
    UNIQUE (id, dispatch_path),
    CHECK ((started_by IS NULL) = (started_at IS NULL))
);

CREATE TABLE dispatch_record (
    id uuid PRIMARY KEY,
    round_id uuid NOT NULL,
    dispatch_path varchar(16) NOT NULL,
    handled_by uuid NOT NULL REFERENCES business_account(id),
    worker_id uuid REFERENCES business_account(id),
    recorded_at timestamptz NOT NULL,
    is_current boolean NOT NULL,
    external_recipient varchar(128),
    transferred_at timestamptz,
    external_arrangement text,
    visit_start timestamptz,
    visit_end timestamptz,
    attendance_requirement text,
    change_reason text,
    FOREIGN KEY (round_id, dispatch_path) REFERENCES repair_round (id, dispatch_path),
    CHECK (
        (dispatch_path = 'INTERNAL' AND worker_id IS NOT NULL AND external_recipient IS NULL
            AND transferred_at IS NULL AND external_arrangement IS NULL AND visit_start IS NOT NULL)
        OR (dispatch_path = 'EXTERNAL' AND worker_id IS NULL
            AND external_recipient IS NOT NULL AND transferred_at IS NOT NULL)
    ),
    CHECK ((visit_start IS NULL AND visit_end IS NULL AND attendance_requirement IS NULL)
        OR (visit_start IS NOT NULL AND visit_end IS NOT NULL AND visit_end > visit_start
            AND attendance_requirement IS NOT NULL AND btrim(attendance_requirement) <> ''))
);

CREATE UNIQUE INDEX dispatch_one_current_per_round_idx ON dispatch_record (round_id) WHERE is_current;
CREATE INDEX dispatch_current_worker_idx ON dispatch_record (worker_id, round_id) WHERE is_current;

CREATE TABLE acceptance_record (
    id uuid PRIMARY KEY,
    round_id uuid NOT NULL UNIQUE REFERENCES repair_round(id),
    student_id uuid NOT NULL REFERENCES business_account(id),
    outcome varchar(16) NOT NULL CHECK (outcome IN ('FIXED', 'NOT_FIXED')),
    reason text,
    accepted_at timestamptz NOT NULL,
    CHECK ((outcome = 'FIXED' AND reason IS NULL)
        OR (outcome = 'NOT_FIXED' AND reason IS NOT NULL AND btrim(reason) <> ''))
);

CREATE TABLE handling_record (
    id uuid PRIMARY KEY,
    round_id uuid NOT NULL REFERENCES repair_round(id),
    actor_id uuid NOT NULL REFERENCES business_account(id),
    operation_type varchar(48) NOT NULL,
    recorded_at timestamptz NOT NULL,
    previous_status varchar(32),
    next_status varchar(32) NOT NULL,
    previous_content text,
    next_content text,
    public_progress text,
    obstruction_reason text,
    next_step text,
    internal_notes text
);

CREATE INDEX handling_round_time_idx ON handling_record (round_id, recorded_at);

CREATE TABLE attachment (
    id uuid PRIMARY KEY,
    order_no varchar(64) NOT NULL REFERENCES work_order(order_no),
    round_id uuid,
    uploaded_by uuid NOT NULL REFERENCES business_account(id),
    purpose varchar(16) NOT NULL CHECK (purpose IN ('FAULT_PHOTO', 'RESULT_PHOTO')),
    media_type varchar(16) NOT NULL CHECK (media_type IN ('image/jpeg', 'image/png')),
    byte_count bigint NOT NULL CHECK (byte_count BETWEEN 1 AND 5242880),
    storage_ref text NOT NULL CHECK (btrim(storage_ref) <> ''),
    visibility varchar(16) NOT NULL CHECK (visibility IN ('PRIVATE', 'SHARED')),
    FOREIGN KEY (round_id, order_no) REFERENCES repair_round (id, order_no),
    CHECK ((purpose = 'RESULT_PHOTO') = (round_id IS NOT NULL))
);

CREATE TABLE rating (
    order_no varchar(64) PRIMARY KEY REFERENCES work_order(order_no),
    student_id uuid NOT NULL REFERENCES business_account(id),
    score smallint NOT NULL CHECK (score BETWEEN 1 AND 5),
    comment text,
    submitted_at timestamptz NOT NULL
);

CREATE TABLE notification_task (
    id uuid PRIMARY KEY,
    round_id uuid NOT NULL REFERENCES repair_round(id),
    recipient_id uuid NOT NULL REFERENCES business_account(id),
    event_key varchar(128) NOT NULL,
    event_type varchar(24) NOT NULL CHECK (event_type IN (
        'SUPPLEMENT_REQUESTED', 'VISIT_SCHEDULED', 'VISIT_CHANGED', 'ACCEPTANCE_REQUESTED'
    )),
    send_status varchar(16) NOT NULL CHECK (send_status IN ('PENDING', 'ACKNOWLEDGED', 'FAILED')),
    created_at timestamptz NOT NULL,
    acknowledged_at timestamptz,
    failure_reason text,
    UNIQUE (event_key, recipient_id),
    CHECK ((send_status = 'ACKNOWLEDGED') = (acknowledged_at IS NOT NULL))
);
