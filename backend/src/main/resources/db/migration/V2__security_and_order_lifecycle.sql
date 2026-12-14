CREATE TABLE app_user (
                          id UUID PRIMARY KEY,
                          email VARCHAR(254) NOT NULL UNIQUE,
                          display_name VARCHAR(160) NOT NULL,
                          password_hash VARCHAR(100) NOT NULL,
                          enabled BOOLEAN NOT NULL DEFAULT TRUE,
                          password_change_required BOOLEAN NOT NULL DEFAULT TRUE,
                          failed_login_attempts INTEGER NOT NULL DEFAULT 0,
                          auth_version BIGINT NOT NULL DEFAULT 0,
                          locked_until TIMESTAMPTZ,
                          created_at TIMESTAMPTZ NOT NULL,
                          updated_at TIMESTAMPTZ NOT NULL,
                          version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE app_user_role (
                               user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
                               role VARCHAR(32) NOT NULL CHECK (role IN ('VIEWER', 'MANAGER', 'ADMIN')),
                               PRIMARY KEY (user_id, role)
);

CREATE TABLE refresh_session (
                                 id UUID PRIMARY KEY,
                                 user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
                                 token_hash VARCHAR(64) NOT NULL UNIQUE,
                                 expires_at TIMESTAMPTZ NOT NULL,
                                 revoked_at TIMESTAMPTZ,
                                 replaced_by UUID,
                                 user_agent VARCHAR(500),
                                 ip_address VARCHAR(64),
                                 created_at TIMESTAMPTZ NOT NULL,
                                 last_used_at TIMESTAMPTZ
);

CREATE INDEX idx_refresh_user
    ON refresh_session(user_id);

CREATE INDEX idx_refresh_expires
    ON refresh_session(expires_at);



-- Миграция существующих сущностей КР 2 без потери записей и связей.
-- Детерминированные UUID позволяют сопоставить данные со старыми integer ID.
ALTER TABLE design_orders DROP CONSTRAINT fk_order_client;
ALTER TABLE design_orders DROP CONSTRAINT fk_order_designer;

ALTER TABLE clients RENAME COLUMN id TO legacy_id;
ALTER TABLE clients DROP CONSTRAINT clients_pkey;
ALTER TABLE clients ALTER COLUMN legacy_id DROP DEFAULT;
ALTER TABLE clients ALTER COLUMN legacy_id DROP NOT NULL;
ALTER TABLE clients ADD CONSTRAINT uq_clients_legacy UNIQUE (legacy_id);
ALTER TABLE clients ADD COLUMN id UUID;
UPDATE clients SET id = md5('design-studio-client:' || legacy_id::text)::uuid;
ALTER TABLE clients ALTER COLUMN id SET NOT NULL;
ALTER TABLE clients ADD PRIMARY KEY (id);
ALTER TABLE clients ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE clients ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE clients ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE clients ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE designers RENAME COLUMN id TO legacy_id;
ALTER TABLE designers DROP CONSTRAINT designers_pkey;
ALTER TABLE designers ALTER COLUMN legacy_id DROP DEFAULT;
ALTER TABLE designers ALTER COLUMN legacy_id DROP NOT NULL;
ALTER TABLE designers ADD CONSTRAINT uq_designers_legacy UNIQUE (legacy_id);
ALTER TABLE designers ADD COLUMN id UUID;
UPDATE designers SET id = md5('design-studio-designer:' || legacy_id::text)::uuid;
ALTER TABLE designers ALTER COLUMN id SET NOT NULL;
ALTER TABLE designers ADD PRIMARY KEY (id);
ALTER TABLE designers ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE designers ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE designers ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE designers ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE design_orders RENAME COLUMN id TO legacy_id;
ALTER TABLE design_orders DROP CONSTRAINT design_orders_pkey;
ALTER TABLE design_orders ALTER COLUMN legacy_id DROP DEFAULT;
ALTER TABLE design_orders ALTER COLUMN legacy_id DROP NOT NULL;
ALTER TABLE design_orders ADD CONSTRAINT uq_orders_legacy UNIQUE (legacy_id);
ALTER TABLE design_orders ADD COLUMN id UUID;
UPDATE design_orders SET id = md5('design-studio-order:' || legacy_id::text)::uuid;
ALTER TABLE design_orders ALTER COLUMN id SET NOT NULL;
ALTER TABLE design_orders ADD PRIMARY KEY (id);
ALTER TABLE design_orders RENAME COLUMN client_id TO legacy_client_id;
ALTER TABLE design_orders RENAME COLUMN designer_id TO legacy_designer_id;
ALTER TABLE design_orders ADD COLUMN client_id UUID;
ALTER TABLE design_orders ADD COLUMN designer_id UUID;
UPDATE design_orders o SET client_id = c.id FROM clients c WHERE c.legacy_id = o.legacy_client_id;
UPDATE design_orders o SET designer_id = d.id FROM designers d WHERE d.legacy_id = o.legacy_designer_id;
ALTER TABLE design_orders ALTER COLUMN client_id SET NOT NULL;
ALTER TABLE design_orders ALTER COLUMN designer_id SET NOT NULL;
ALTER TABLE design_orders ADD CONSTRAINT fk_order_client FOREIGN KEY (client_id) REFERENCES clients(id);
ALTER TABLE design_orders ADD CONSTRAINT fk_order_designer FOREIGN KEY (designer_id) REFERENCES designers(id);
ALTER TABLE design_orders DROP COLUMN legacy_client_id;
ALTER TABLE design_orders DROP COLUMN legacy_designer_id;
ALTER TABLE design_orders ADD COLUMN external_id VARCHAR(100);
UPDATE design_orders SET external_id = 'DS-' || lpad(legacy_id::text, GREATEST(4, length(legacy_id::text)), '0');
ALTER TABLE design_orders ALTER COLUMN external_id SET NOT NULL;
ALTER TABLE design_orders ADD CONSTRAINT uq_order_external_id UNIQUE (external_id);
ALTER TABLE design_orders ADD COLUMN urgent BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE design_orders ADD COLUMN priority VARCHAR(16) NOT NULL DEFAULT 'LOW';
UPDATE design_orders SET priority = 'MEDIUM' WHERE status NOT IN ('DONE', 'CANCELLED') AND price >= 100000;
ALTER TABLE design_orders ADD CONSTRAINT chk_order_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH'));
ALTER TABLE design_orders ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE design_orders ADD COLUMN archived_at TIMESTAMPTZ;
ALTER TABLE design_orders ADD COLUMN archived_by UUID REFERENCES app_user(id);
ALTER TABLE design_orders ADD COLUMN created_by UUID REFERENCES app_user(id);
ALTER TABLE design_orders ADD COLUMN updated_by UUID REFERENCES app_user(id);
ALTER TABLE design_orders ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE design_orders ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE design_orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
UPDATE design_orders SET created_at = created_date::timestamp AT TIME ZONE 'UTC';

CREATE TABLE order_tag (
    order_id UUID NOT NULL REFERENCES design_orders(id) ON DELETE CASCADE,
    tag VARCHAR(50) NOT NULL,
    PRIMARY KEY (order_id, tag),
    CONSTRAINT chk_order_tag_not_blank CHECK (length(trim(tag)) > 0)
);
CREATE TABLE order_note (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES design_orders(id) ON DELETE CASCADE,
    author_id UUID NOT NULL REFERENCES app_user(id),
    body VARCHAR(4000) NOT NULL,
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_order_note_not_blank CHECK (length(trim(body)) > 0)
);

CREATE INDEX idx_orders_title ON design_orders(title);
CREATE INDEX idx_orders_external ON design_orders(external_id);
CREATE INDEX idx_orders_client ON design_orders(client_id);
CREATE INDEX idx_orders_designer ON design_orders(designer_id);
CREATE INDEX idx_orders_status ON design_orders(status);
CREATE INDEX idx_orders_archived ON design_orders(archived);
CREATE INDEX idx_orders_priority ON design_orders(priority);
CREATE INDEX idx_orders_urgent ON design_orders(urgent);
CREATE INDEX idx_orders_price ON design_orders(price);
CREATE INDEX idx_orders_created ON design_orders(created_date);
CREATE INDEX idx_orders_updated ON design_orders(updated_at);
CREATE INDEX idx_clients_name ON clients(full_name);
CREATE INDEX idx_designers_name ON designers(full_name);
CREATE INDEX idx_order_tag_value ON order_tag(tag);
CREATE INDEX idx_order_note_history ON order_note(order_id, pinned DESC, created_at DESC);

COMMENT ON TABLE design_orders IS 'Заказы дизайн-студии из КР 1 и КР 2 с расширением КР 3';
COMMENT ON COLUMN design_orders.legacy_id IS 'Исходный integer ID до перехода на UUID';
COMMENT ON COLUMN design_orders.priority IS 'LOW для DONE/CANCELLED, HIGH для срочного, MEDIUM при цене от 100000, иначе LOW';

CREATE TABLE audit_event (
                             id UUID PRIMARY KEY,
                             actor_id UUID,
                             actor_email VARCHAR(254),
                             event_type VARCHAR(80) NOT NULL,
                             entity_type VARCHAR(80),
                             entity_id UUID,
                             summary VARCHAR(1000) NOT NULL,
                             correlation_id VARCHAR(100),
                             ip_address VARCHAR(64),
                             user_agent VARCHAR(500),
                             occurred_at TIMESTAMPTZ NOT NULL,
                             details_json TEXT
);

CREATE INDEX idx_audit_occurred
    ON audit_event(occurred_at DESC);

CREATE INDEX idx_audit_actor
    ON audit_event(actor_email);

CREATE INDEX idx_audit_entity
    ON audit_event(entity_type, entity_id);
