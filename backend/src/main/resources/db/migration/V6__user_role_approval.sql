-- ==============================================================================
-- V6: Role Approval Workflow for Self-Signup Requests
-- Elevated role requests (ADMIN, WAREHOUSE_MANAGER, PROCUREMENT) start inactive
-- with approval_status='PENDING' until an existing ADMIN approves them.
-- ==============================================================================

ALTER TABLE users
    ADD COLUMN requested_role  VARCHAR(40),
    ADD COLUMN approval_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD CONSTRAINT chk_users_approval_status
        CHECK (approval_status IN ('APPROVED', 'PENDING', 'REJECTED'));

CREATE INDEX idx_users_approval_status ON users (approval_status);
