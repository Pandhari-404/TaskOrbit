-- ============================================================================
-- TaskOrbit Multi-Tenant Field Service Management Platform
-- V1: Initial Normalized PostgreSQL Schema
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ----------------------------------------------------------------------------
-- 1. Platform & Tenant Core
-- ----------------------------------------------------------------------------
CREATE TABLE platform_settings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    setting_key     VARCHAR(100) NOT NULL UNIQUE,
    setting_value   TEXT,
    description     VARCHAR(255),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE subscription_plans (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL UNIQUE,
    name                    VARCHAR(80) NOT NULL,
    description             TEXT,
    monthly_price_inr       NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    yearly_price_inr        NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    max_technicians         INTEGER NOT NULL DEFAULT 3,
    max_monthly_jobs        INTEGER NOT NULL DEFAULT 50,
    max_customers           INTEGER NOT NULL DEFAULT 100,
    max_users               INTEGER NOT NULL DEFAULT 5,
    features_json           TEXT,
    maps_enabled            BOOLEAN NOT NULL DEFAULT FALSE,
    inventory_enabled       BOOLEAN NOT NULL DEFAULT FALSE,
    whatsapp_enabled        BOOLEAN NOT NULL DEFAULT FALSE,
    analytics_enabled       BOOLEAN NOT NULL DEFAULT FALSE,
    dispatch_smart_enabled  BOOLEAN NOT NULL DEFAULT FALSE,
    active                  BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order              INTEGER NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE companies (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                    VARCHAR(160) NOT NULL,
    slug                    VARCHAR(100) NOT NULL UNIQUE,
    business_category       VARCHAR(80) NOT NULL,
    owner_name              VARCHAR(120) NOT NULL,
    email                   VARCHAR(160) NOT NULL,
    phone                   VARCHAR(20) NOT NULL,
    gstin                   VARCHAR(20),
    address_line            VARCHAR(300) NOT NULL,
    city                    VARCHAR(100) NOT NULL,
    district                VARCHAR(100),
    state                   VARCHAR(100) NOT NULL,
    state_code              VARCHAR(4),
    pin_code                VARCHAR(10) NOT NULL,
    logo_url                VARCHAR(500),
    status                  VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    onboarding_completed    BOOLEAN NOT NULL DEFAULT FALSE,
    trial_ends_at           TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at              TIMESTAMPTZ,
    CONSTRAINT chk_company_status CHECK (status IN ('PENDING','ACTIVE','SUSPENDED','REJECTED'))
);

CREATE TABLE company_settings (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id                  UUID NOT NULL UNIQUE REFERENCES companies(id) ON DELETE CASCADE,
    invoice_prefix              VARCHAR(16) NOT NULL DEFAULT 'INV',
    default_gst_mode            VARCHAR(20) NOT NULL DEFAULT 'TAX_EXCLUSIVE',
    default_gst_rate            NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    tax_registered              BOOLEAN NOT NULL DEFAULT FALSE,
    place_of_supply_state       VARCHAR(100),
    invoice_terms               TEXT,
    invoice_footer              TEXT,
    payment_upi_id              VARCHAR(120),
    bank_account_name           VARCHAR(160),
    bank_account_number         VARCHAR(40),
    bank_ifsc                   VARCHAR(20),
    razorpay_enabled            BOOLEAN NOT NULL DEFAULT FALSE,
    cash_payment_enabled        BOOLEAN NOT NULL DEFAULT TRUE,
    working_days_csv            VARCHAR(60) NOT NULL DEFAULT 'MON,TUE,WED,THU,FRI,SAT',
    working_hours_start         VARCHAR(10) NOT NULL DEFAULT '09:00',
    working_hours_end           VARCHAR(10) NOT NULL DEFAULT '19:00',
    slot_duration_minutes       INTEGER NOT NULL DEFAULT 60,
    service_pin_codes           TEXT,
    location_tracking_enabled   BOOLEAN NOT NULL DEFAULT FALSE,
    location_retention_days     INTEGER NOT NULL DEFAULT 30,
    email_notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    whatsapp_opt_in_enabled     BOOLEAN NOT NULL DEFAULT FALSE,
    in_app_notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    einvoice_integration_mode   VARCHAR(30) NOT NULL DEFAULT 'DISABLED',
    timezone                    VARCHAR(40) NOT NULL DEFAULT 'Asia/Kolkata',
    currency                    VARCHAR(10) NOT NULL DEFAULT 'INR',
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE company_holidays (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    holiday_date    DATE NOT NULL,
    name            VARCHAR(120) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_company_holiday UNIQUE (company_id, holiday_date)
);

-- ----------------------------------------------------------------------------
-- 2. RBAC & Users
-- ----------------------------------------------------------------------------
CREATE TABLE roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(40) NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE permissions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(80) NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE role_permissions (
    role_id       UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE users (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID REFERENCES companies(id) ON DELETE CASCADE,
    full_name           VARCHAR(120) NOT NULL,
    email               VARCHAR(160) NOT NULL UNIQUE,
    phone               VARCHAR(20),
    password_hash       VARCHAR(255) NOT NULL,
    avatar_url          VARCHAR(500),
    status              VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    email_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    last_login_at       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ,
    CONSTRAINT chk_user_status CHECK (status IN ('ACTIVE','INACTIVE','SUSPENDED','PENDING'))
);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked     BOOLEAN NOT NULL DEFAULT FALSE,
    user_agent  VARCHAR(255),
    ip_address  VARCHAR(64),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE password_reset_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    used        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE email_verification_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    used        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 3. Subscriptions
-- ----------------------------------------------------------------------------
CREATE TABLE subscriptions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    plan_id             UUID NOT NULL REFERENCES subscription_plans(id),
    status              VARCHAR(24) NOT NULL DEFAULT 'TRIAL',
    billing_cycle       VARCHAR(16) NOT NULL DEFAULT 'MONTHLY',
    start_date          DATE NOT NULL,
    end_date            DATE NOT NULL,
    renewal_date        DATE,
    auto_renew          BOOLEAN NOT NULL DEFAULT FALSE,
    amount_inr          NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    cancelled_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_sub_status CHECK (status IN ('TRIAL','ACTIVE','PAST_DUE','CANCELLED','EXPIRED'))
);

CREATE TABLE subscription_payments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    subscription_id     UUID NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
    plan_id             UUID NOT NULL REFERENCES subscription_plans(id),
    amount_inr          NUMERIC(12,2) NOT NULL,
    currency            VARCHAR(10) NOT NULL DEFAULT 'INR',
    payment_method      VARCHAR(40) NOT NULL,
    gateway_order_id    VARCHAR(120),
    gateway_payment_id  VARCHAR(120),
    status              VARCHAR(24) NOT NULL DEFAULT 'COMPLETED',
    paid_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 4. Stored Files Metadata
-- ----------------------------------------------------------------------------
CREATE TABLE stored_files (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID REFERENCES companies(id) ON DELETE CASCADE,
    uploaded_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    original_filename   VARCHAR(255) NOT NULL,
    stored_filename     VARCHAR(255) NOT NULL UNIQUE,
    content_type        VARCHAR(120) NOT NULL,
    size_bytes          BIGINT NOT NULL,
    category            VARCHAR(40) NOT NULL DEFAULT 'GENERAL',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 5. Customers & Technicians
-- ----------------------------------------------------------------------------
CREATE TABLE customers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    user_id             UUID REFERENCES users(id) ON DELETE SET NULL,
    full_name           VARCHAR(140) NOT NULL,
    phone               VARCHAR(20) NOT NULL,
    email               VARCHAR(160),
    gstin               VARCHAR(20),
    customer_type       VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL',
    address_line        VARCHAR(300) NOT NULL,
    landmark            VARCHAR(160),
    locality            VARCHAR(120),
    city                VARCHAR(100) NOT NULL,
    district            VARCHAR(100),
    state               VARCHAR(100) NOT NULL,
    pin_code            VARCHAR(10) NOT NULL,
    latitude            DOUBLE PRECISION,
    longitude           DOUBLE PRECISION,
    whatsapp_opt_in     BOOLEAN NOT NULL DEFAULT FALSE,
    notes               TEXT,
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ,
    CONSTRAINT chk_customer_type CHECK (customer_type IN ('INDIVIDUAL','BUSINESS'))
);

CREATE TABLE technicians (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id                  UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    user_id                     UUID REFERENCES users(id) ON DELETE SET NULL,
    full_name                   VARCHAR(140) NOT NULL,
    phone                       VARCHAR(20) NOT NULL,
    email                       VARCHAR(160),
    profile_image_url           VARCHAR(500),
    experience_years            NUMERIC(4,1) NOT NULL DEFAULT 0.0,
    working_area                VARCHAR(200),
    pin_codes_served            TEXT,
    service_categories_csv      TEXT,
    availability_status         VARCHAR(24) NOT NULL DEFAULT 'AVAILABLE',
    working_status              VARCHAR(24) NOT NULL DEFAULT 'ON_DUTY',
    location_tracking_consent   BOOLEAN NOT NULL DEFAULT FALSE,
    consent_granted_at          TIMESTAMPTZ,
    last_latitude               DOUBLE PRECISION,
    last_longitude              DOUBLE PRECISION,
    last_location_updated_at    TIMESTAMPTZ,
    rating_avg                  NUMERIC(3,2) NOT NULL DEFAULT 0.00,
    active                      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at                  TIMESTAMPTZ,
    CONSTRAINT chk_tech_avail CHECK (availability_status IN ('AVAILABLE','BUSY','OFF_DUTY','ON_LEAVE'))
);

CREATE TABLE technician_skills (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    technician_id   UUID NOT NULL REFERENCES technicians(id) ON DELETE CASCADE,
    skill_name      VARCHAR(100) NOT NULL,
    proficiency     VARCHAR(24) NOT NULL DEFAULT 'INTERMEDIATE',
    CONSTRAINT uq_tech_skill UNIQUE (technician_id, skill_name)
);

CREATE TABLE technician_availability (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    technician_id   UUID NOT NULL REFERENCES technicians(id) ON DELETE CASCADE,
    day_of_week     VARCHAR(12) NOT NULL,
    start_time      VARCHAR(10) NOT NULL DEFAULT '09:00',
    end_time        VARCHAR(10) NOT NULL DEFAULT '18:00',
    is_available    BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_tech_day UNIQUE (technician_id, day_of_week)
);

CREATE TABLE technician_locations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    technician_id   UUID NOT NULL REFERENCES technicians(id) ON DELETE CASCADE,
    latitude        DOUBLE PRECISION NOT NULL,
    longitude       DOUBLE PRECISION NOT NULL,
    accuracy_meters DOUBLE PRECISION,
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 6. Service Catalog
-- ----------------------------------------------------------------------------
CREATE TABLE service_categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id  UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    icon        VARCHAR(40),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order  INTEGER NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_category_company_name UNIQUE (company_id, name)
);

CREATE TABLE services (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id              UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    category_id             UUID REFERENCES service_categories(id) ON DELETE SET NULL,
    name                    VARCHAR(140) NOT NULL,
    code                    VARCHAR(40),
    description             TEXT,
    base_price_inr          NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    estimated_duration_min  INTEGER NOT NULL DEFAULT 60,
    image_url               VARCHAR(500),
    sac_hsn_code            VARCHAR(20),
    gst_applicable          BOOLEAN NOT NULL DEFAULT TRUE,
    gst_rate                NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    tax_mode                VARCHAR(20) NOT NULL DEFAULT 'TAX_EXCLUSIVE',
    available               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at              TIMESTAMPTZ,
    CONSTRAINT chk_service_tax_mode CHECK (tax_mode IN ('TAX_EXCLUSIVE','TAX_INCLUSIVE','EXEMPT'))
);

-- ----------------------------------------------------------------------------
-- 7. Bookings, Jobs & Scheduling
-- ----------------------------------------------------------------------------
CREATE TABLE bookings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    booking_ref         VARCHAR(40) NOT NULL,
    customer_id         UUID NOT NULL REFERENCES customers(id),
    service_id          UUID NOT NULL REFERENCES services(id),
    scheduled_date      DATE NOT NULL,
    preferred_time_slot VARCHAR(40) NOT NULL,
    service_address     VARCHAR(350) NOT NULL,
    city                VARCHAR(100) NOT NULL,
    state               VARCHAR(100) NOT NULL,
    pin_code            VARCHAR(10) NOT NULL,
    latitude            DOUBLE PRECISION,
    longitude           DOUBLE PRECISION,
    problem_description TEXT,
    estimated_amount    NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    status              VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    rejection_reason    TEXT,
    source              VARCHAR(30) NOT NULL DEFAULT 'PORTAL',
    created_by_user_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ,
    CONSTRAINT uq_booking_ref UNIQUE (company_id, booking_ref),
    CONSTRAINT chk_booking_status CHECK (status IN ('PENDING','CONFIRMED','ASSIGNED','IN_PROGRESS','COMPLETED','CANCELLED','REJECTED'))
);

CREATE TABLE booking_attachments (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id  UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    booking_id  UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    file_id     UUID NOT NULL REFERENCES stored_files(id) ON DELETE CASCADE,
    caption     VARCHAR(255),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE jobs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_code            VARCHAR(40) NOT NULL,
    booking_id          UUID REFERENCES bookings(id) ON DELETE SET NULL,
    customer_id         UUID NOT NULL REFERENCES customers(id),
    service_id          UUID NOT NULL REFERENCES services(id),
    technician_id       UUID REFERENCES technicians(id) ON DELETE SET NULL,
    scheduled_date      DATE NOT NULL,
    scheduled_time      VARCHAR(16) NOT NULL,
    duration_minutes    INTEGER NOT NULL DEFAULT 60,
    priority            VARCHAR(16) NOT NULL DEFAULT 'MEDIUM',
    service_address     VARCHAR(350) NOT NULL,
    city                VARCHAR(100) NOT NULL,
    state               VARCHAR(100) NOT NULL,
    pin_code            VARCHAR(10) NOT NULL,
    latitude            DOUBLE PRECISION,
    longitude           DOUBLE PRECISION,
    problem_description TEXT,
    status              VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    estimated_cost      NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    final_cost          NUMERIC(12,2),
    completion_summary  TEXT,
    accepted_at         TIMESTAMPTZ,
    started_at          TIMESTAMPTZ,
    completed_at        TIMESTAMPTZ,
    created_by_user_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ,
    CONSTRAINT uq_job_code UNIQUE (company_id, job_code),
    CONSTRAINT chk_job_priority CHECK (priority IN ('LOW','MEDIUM','HIGH','URGENT')),
    CONSTRAINT chk_job_status CHECK (status IN ('OPEN','ASSIGNED','ACCEPTED','TRAVELLING','ARRIVED','IN_PROGRESS','COMPLETED','CANCELLED','REJECTED'))
);

CREATE TABLE job_assignments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id              UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    technician_id       UUID NOT NULL REFERENCES technicians(id),
    assigned_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    assignment_type     VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    score               NUMERIC(5,2),
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    notes               VARCHAR(255),
    assigned_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE job_status_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id              UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    from_status         VARCHAR(24),
    to_status           VARCHAR(24) NOT NULL,
    changed_by_user_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    changed_by_name     VARCHAR(120),
    note                TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE job_notes (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id          UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    author_user_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    author_name     VARCHAR(120),
    note_type       VARCHAR(20) NOT NULL DEFAULT 'WORK',
    content         TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_note_type CHECK (note_type IN ('WORK','INTERNAL','CUSTOMER'))
);

CREATE TABLE job_attachments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id          UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    file_id         UUID NOT NULL REFERENCES stored_files(id) ON DELETE CASCADE,
    stage           VARCHAR(20) NOT NULL DEFAULT 'BEFORE',
    caption         VARCHAR(255),
    uploaded_by_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_attach_stage CHECK (stage IN ('BEFORE','AFTER','ISSUE','RECEIPT','OTHER'))
);

CREATE TABLE appointments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id          UUID REFERENCES jobs(id) ON DELETE CASCADE,
    technician_id   UUID REFERENCES technicians(id) ON DELETE SET NULL,
    customer_id     UUID REFERENCES customers(id) ON DELETE SET NULL,
    title           VARCHAR(160) NOT NULL,
    start_time      TIMESTAMPTZ NOT NULL,
    end_time        TIMESTAMPTZ NOT NULL,
    status          VARCHAR(24) NOT NULL DEFAULT 'SCHEDULED',
    notes           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 8. Inventory & Suppliers
-- ----------------------------------------------------------------------------
CREATE TABLE suppliers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    name            VARCHAR(140) NOT NULL,
    contact_person  VARCHAR(120),
    phone           VARCHAR(20),
    email           VARCHAR(160),
    gstin           VARCHAR(20),
    address         VARCHAR(300),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE inventory_items (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    supplier_id         UUID REFERENCES suppliers(id) ON DELETE SET NULL,
    name                VARCHAR(140) NOT NULL,
    sku                 VARCHAR(60) NOT NULL,
    category            VARCHAR(80) NOT NULL,
    unit                VARCHAR(24) NOT NULL DEFAULT 'PCS',
    available_quantity  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    min_stock_level     NUMERIC(12,2) NOT NULL DEFAULT 5.00,
    purchase_price      NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    selling_price       NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    gst_rate            NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ,
    CONSTRAINT uq_inventory_sku UNIQUE (company_id, sku)
);

CREATE TABLE inventory_transactions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    item_id             UUID NOT NULL REFERENCES inventory_items(id),
    job_id              UUID REFERENCES jobs(id) ON DELETE SET NULL,
    transaction_type    VARCHAR(24) NOT NULL,
    quantity_delta      NUMERIC(12,2) NOT NULL,
    balance_after       NUMERIC(12,2) NOT NULL,
    unit_cost           NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    reference_note      VARCHAR(255),
    performed_by_id     UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_inv_tx_type CHECK (transaction_type IN ('PURCHASE','JOB_USAGE','ADJUSTMENT','RETURN'))
);

CREATE TABLE job_materials (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id  UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id      UUID NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    item_id     UUID NOT NULL REFERENCES inventory_items(id),
    quantity    NUMERIC(12,2) NOT NULL,
    unit_price  NUMERIC(12,2) NOT NULL,
    total_price NUMERIC(12,2) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 9. GST Invoices & Payments
-- ----------------------------------------------------------------------------
CREATE TABLE invoice_sequences (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    financial_year  VARCHAR(12) NOT NULL,
    last_number     INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_invoice_seq UNIQUE (company_id, financial_year)
);

CREATE TABLE invoices (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id              UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    invoice_number          VARCHAR(40) NOT NULL,
    financial_year          VARCHAR(12) NOT NULL,
    document_type           VARCHAR(24) NOT NULL DEFAULT 'TAX_INVOICE',
    job_id                  UUID REFERENCES jobs(id) ON DELETE SET NULL,
    customer_id             UUID NOT NULL REFERENCES customers(id),
    company_name_snapshot   VARCHAR(160) NOT NULL,
    company_address_snapshot VARCHAR(350),
    company_gstin_snapshot  VARCHAR(20),
    customer_name_snapshot  VARCHAR(140) NOT NULL,
    customer_address_snapshot VARCHAR(350),
    customer_gstin_snapshot VARCHAR(20),
    place_of_supply_state   VARCHAR(100),
    inter_state             BOOLEAN NOT NULL DEFAULT FALSE,
    invoice_date            DATE NOT NULL,
    due_date                DATE NOT NULL,
    subtotal_amount         NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    discount_amount         NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    taxable_amount          NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    cgst_amount             NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    sgst_amount             NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    igst_amount             NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    total_tax_amount        NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    total_amount            NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    paid_amount             NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    balance_amount          NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    status                  VARCHAR(24) NOT NULL DEFAULT 'ISSUED',
    einvoice_status         VARCHAR(30) NOT NULL DEFAULT 'NOT_APPLICABLE',
    einvoice_irn            VARCHAR(120),
    notes                   TEXT,
    terms                   TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_invoice_num UNIQUE (company_id, invoice_number),
    CONSTRAINT chk_invoice_status CHECK (status IN ('DRAFT','ISSUED','PARTIALLY_PAID','PAID','OVERDUE','CANCELLED','CREDIT_NOTE'))
);

CREATE TABLE invoice_items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    invoice_id      UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    description     VARCHAR(255) NOT NULL,
    sac_hsn_code    VARCHAR(20),
    quantity        NUMERIC(12,2) NOT NULL DEFAULT 1.00,
    unit_price      NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    tax_mode        VARCHAR(20) NOT NULL DEFAULT 'TAX_EXCLUSIVE',
    gst_rate        NUMERIC(5,2) NOT NULL DEFAULT 0.00,
    taxable_amount  NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    cgst_rate       NUMERIC(5,2) NOT NULL DEFAULT 0.00,
    cgst_amount     NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    sgst_rate       NUMERIC(5,2) NOT NULL DEFAULT 0.00,
    sgst_amount     NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    igst_rate       NUMERIC(5,2) NOT NULL DEFAULT 0.00,
    igst_amount     NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    line_total      NUMERIC(14,2) NOT NULL DEFAULT 0.00
);

CREATE TABLE payments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    invoice_id          UUID NOT NULL REFERENCES invoices(id),
    customer_id         UUID NOT NULL REFERENCES customers(id),
    receipt_number      VARCHAR(40) NOT NULL,
    amount_inr          NUMERIC(14,2) NOT NULL,
    currency            VARCHAR(10) NOT NULL DEFAULT 'INR',
    payment_method      VARCHAR(30) NOT NULL,
    gateway_provider    VARCHAR(30) NOT NULL DEFAULT 'INTERNAL',
    gateway_order_id    VARCHAR(120),
    gateway_payment_id  VARCHAR(120),
    status              VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    idempotency_key     VARCHAR(120),
    reference_note      VARCHAR(255),
    recorded_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    paid_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_receipt_num UNIQUE (company_id, receipt_number),
    CONSTRAINT uq_payment_idempotency UNIQUE (idempotency_key),
    CONSTRAINT chk_payment_status CHECK (status IN ('PENDING','PAID','FAILED','REFUNDED','PARTIALLY_REFUNDED'))
);

CREATE TABLE payment_transactions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    payment_id          UUID NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    event_type          VARCHAR(40) NOT NULL,
    gateway_event_id    VARCHAR(120),
    amount_inr          NUMERIC(14,2) NOT NULL,
    status              VARCHAR(24) NOT NULL,
    signature_verified  BOOLEAN NOT NULL DEFAULT FALSE,
    payload_summary     TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 10. Notifications, Reviews, Support & Audit
-- ----------------------------------------------------------------------------
CREATE TABLE notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID REFERENCES companies(id) ON DELETE CASCADE,
    user_id         UUID REFERENCES users(id) ON DELETE CASCADE,
    type            VARCHAR(40) NOT NULL,
    channel         VARCHAR(20) NOT NULL DEFAULT 'IN_APP',
    title           VARCHAR(160) NOT NULL,
    message         TEXT NOT NULL,
    entity_type     VARCHAR(40),
    entity_id       UUID,
    read_flag       BOOLEAN NOT NULL DEFAULT FALSE,
    delivery_status VARCHAR(24) NOT NULL DEFAULT 'DELIVERED',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE notification_templates (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    event_type          VARCHAR(40) NOT NULL,
    channel             VARCHAR(20) NOT NULL,
    template_name       VARCHAR(100) NOT NULL,
    subject             VARCHAR(200),
    body_template       TEXT NOT NULL,
    provider_template_id VARCHAR(120),
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notif_tmpl UNIQUE (company_id, event_type, channel)
);

CREATE TABLE reviews (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id          UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    job_id              UUID NOT NULL UNIQUE REFERENCES jobs(id) ON DELETE CASCADE,
    customer_id         UUID NOT NULL REFERENCES customers(id),
    technician_id       UUID REFERENCES technicians(id) ON DELETE SET NULL,
    service_id          UUID REFERENCES services(id) ON DELETE SET NULL,
    overall_rating      INTEGER NOT NULL,
    technician_rating   INTEGER NOT NULL,
    service_rating      INTEGER NOT NULL,
    comment             TEXT,
    status              VARCHAR(24) NOT NULL DEFAULT 'PUBLISHED',
    admin_response      TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_review_overall CHECK (overall_rating BETWEEN 1 AND 5),
    CONSTRAINT chk_review_tech CHECK (technician_rating BETWEEN 1 AND 5),
    CONSTRAINT chk_review_service CHECK (service_rating BETWEEN 1 AND 5)
);

CREATE TABLE support_tickets (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    ticket_number   VARCHAR(40) NOT NULL UNIQUE,
    created_by_id   UUID REFERENCES users(id) ON DELETE SET NULL,
    category        VARCHAR(60) NOT NULL,
    priority        VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    subject         VARCHAR(200) NOT NULL,
    description     TEXT NOT NULL,
    attachment_id   UUID REFERENCES stored_files(id) ON DELETE SET NULL,
    status          VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_ticket_status CHECK (status IN ('OPEN','IN_PROGRESS','WAITING_FOR_RESPONSE','RESOLVED','CLOSED'))
);

CREATE TABLE support_replies (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID NOT NULL REFERENCES companies(id) ON DELETE CASCADE,
    ticket_id       UUID NOT NULL REFERENCES support_tickets(id) ON DELETE CASCADE,
    author_user_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    author_name     VARCHAR(120) NOT NULL,
    author_role     VARCHAR(40),
    message         TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    company_id      UUID REFERENCES companies(id) ON DELETE SET NULL,
    user_id         UUID REFERENCES users(id) ON DELETE SET NULL,
    user_email      VARCHAR(160),
    action          VARCHAR(80) NOT NULL,
    entity_type     VARCHAR(60),
    entity_id       VARCHAR(80),
    details         TEXT,
    ip_address      VARCHAR(64),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
