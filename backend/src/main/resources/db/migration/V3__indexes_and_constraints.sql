-- ============================================================================
-- TaskOrbit V3: Performance Indexes for Multi-Tenant Queries
-- ============================================================================

CREATE INDEX idx_users_company ON users(company_id);
CREATE INDEX idx_customers_company_active ON customers(company_id, active) WHERE deleted_at IS NULL;
CREATE INDEX idx_customers_company_pin ON customers(company_id, pin_code);
CREATE INDEX idx_technicians_company_status ON technicians(company_id, availability_status) WHERE deleted_at IS NULL;
CREATE INDEX idx_tech_locations_tech_time ON technician_locations(technician_id, recorded_at DESC);
CREATE INDEX idx_services_company_cat ON services(company_id, category_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_bookings_company_status ON bookings(company_id, status);
CREATE INDEX idx_bookings_company_date ON bookings(company_id, scheduled_date);
CREATE INDEX idx_bookings_customer ON bookings(customer_id);
CREATE INDEX idx_jobs_company_status ON jobs(company_id, status);
CREATE INDEX idx_jobs_company_date ON jobs(company_id, scheduled_date);
CREATE INDEX idx_jobs_tech_date ON jobs(technician_id, scheduled_date);
CREATE INDEX idx_jobs_customer ON jobs(customer_id);
CREATE INDEX idx_job_history_job ON job_status_history(job_id, created_at);
CREATE INDEX idx_appointments_company_time ON appointments(company_id, start_time, end_time);
CREATE INDEX idx_inventory_company_cat ON inventory_items(company_id, category);
CREATE INDEX idx_inv_tx_item ON inventory_transactions(item_id, created_at DESC);
CREATE INDEX idx_invoices_company_status ON invoices(company_id, status);
CREATE INDEX idx_invoices_company_date ON invoices(company_id, invoice_date);
CREATE INDEX idx_invoices_customer ON invoices(customer_id);
CREATE INDEX idx_payments_company_status ON payments(company_id, status);
CREATE INDEX idx_payments_invoice ON payments(invoice_id);
CREATE INDEX idx_notifications_user_read ON notifications(user_id, read_flag, created_at DESC);
CREATE INDEX idx_reviews_company ON reviews(company_id, created_at DESC);
CREATE INDEX idx_support_company_status ON support_tickets(company_id, status);
CREATE INDEX idx_audit_company_time ON audit_logs(company_id, created_at DESC);
