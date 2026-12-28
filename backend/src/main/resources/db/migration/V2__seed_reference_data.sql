-- ============================================================================
-- TaskOrbit V2: Reference Data (Roles, Permissions, Subscription Plans)
-- ============================================================================

INSERT INTO roles (name, description) VALUES
    ('SUPER_ADMIN', 'Platform owner with global administration privileges'),
    ('COMPANY_OWNER', 'Workspace owner with full company access'),
    ('ADMIN', 'Company administrator managing operations and billing'),
    ('DISPATCHER', 'Schedules jobs and assigns technicians'),
    ('TECHNICIAN', 'Field service technician executing assigned jobs'),
    ('CUSTOMER', 'End customer booking services and tracking jobs')
ON CONFLICT (name) DO NOTHING;

INSERT INTO permissions (code, description) VALUES
    ('PLATFORM_MANAGE', 'Manage companies, plans, and platform settings'),
    ('COMPANY_MANAGE', 'Manage company profile, settings, and team'),
    ('CUSTOMER_READ', 'View customers'),
    ('CUSTOMER_WRITE', 'Create, update, and deactivate customers'),
    ('TECHNICIAN_READ', 'View technicians'),
    ('TECHNICIAN_WRITE', 'Create, update, and deactivate technicians'),
    ('SERVICE_WRITE', 'Manage service catalog and categories'),
    ('BOOKING_MANAGE', 'Accept, reject, edit, and convert bookings'),
    ('JOB_MANAGE', 'Create, assign, and manage service jobs'),
    ('JOB_EXECUTE', 'Execute assigned field jobs'),
    ('DISPATCH_MANAGE', 'Use dispatch center and smart assignment'),
    ('INVENTORY_MANAGE', 'Manage stock, suppliers, and material usage'),
    ('INVOICE_MANAGE', 'Generate and manage GST invoices'),
    ('PAYMENT_MANAGE', 'Collect, verify, and refund payments'),
    ('REPORT_READ', 'View and export business analytics'),
    ('REVIEW_MODERATE', 'Moderate customer reviews'),
    ('SUBSCRIPTION_MANAGE', 'Manage workspace subscription plan'),
    ('SUPPORT_MANAGE', 'Manage support tickets')
ON CONFLICT (code) DO NOTHING;

INSERT INTO subscription_plans (
    code, name, description, monthly_price_inr, yearly_price_inr,
    max_technicians, max_monthly_jobs, max_customers, max_users,
    maps_enabled, inventory_enabled, whatsapp_enabled, analytics_enabled, dispatch_smart_enabled,
    features_json, active, sort_order
) VALUES
(
    'FREE', 'Free',
    'Get started with essential field service operations for solo operators and small teams.',
    0.00, 0.00, 3, 50, 100, 5,
    false, false, false, false, false,
    '["Up to 3 technicians","50 monthly jobs","100 customers","Basic dashboard & bookings"]',
    true, 1
),
(
    'STARTER', 'Starter',
    'Scheduling, GST invoicing, and reporting for growing local service teams.',
    999.00, 9990.00, 10, 250, 1000, 15,
    false, false, false, true, false,
    '["Up to 10 technicians","250 monthly jobs","Calendar scheduling (IST)","GST invoicing & PDF","Basic reports"]',
    true, 2
),
(
    'PROFESSIONAL', 'Professional',
    'Advanced dispatch, maps, inventory tracking, WhatsApp notifications, and full analytics.',
    2499.00, 24990.00, 35, 1500, 5000, 50,
    true, true, true, true, true,
    '["Up to 35 technicians","1,500 monthly jobs","Smart dispatch & maps","Inventory management","WhatsApp & Email alerts","Advanced analytics"]',
    true, 3
),
(
    'ENTERPRISE', 'Enterprise',
    'High-volume multi-branch operations with custom limits and priority support.',
    5999.00, 59990.00, 500, 50000, 100000, 500,
    true, true, true, true, true,
    '["Up to 500 technicians","50,000 monthly jobs","All Professional features","Priority support","Custom GST/ERP hooks","Audit & compliance controls"]',
    true, 4
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO platform_settings (setting_key, setting_value, description) VALUES
    ('PLATFORM_NAME', 'TaskOrbit', 'Platform brand name'),
    ('SUPPORT_EMAIL', 'support@taskorbit.in', 'Platform support email'),
    ('DEFAULT_TRIAL_DAYS', '14', 'Default free trial days for new workspaces'),
    ('DEFAULT_CURRENCY', 'INR', 'Default billing currency'),
    ('DEFAULT_TIMEZONE', 'Asia/Kolkata', 'Default platform timezone')
ON CONFLICT (setting_key) DO NOTHING;
