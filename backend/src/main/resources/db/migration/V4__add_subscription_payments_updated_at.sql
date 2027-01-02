-- Add updated_at column to subscription_payments to match BaseEntity / TenantEntity
ALTER TABLE subscription_payments
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
