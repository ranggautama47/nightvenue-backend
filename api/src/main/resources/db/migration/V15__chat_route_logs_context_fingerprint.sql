ALTER TABLE chat_route_logs ADD COLUMN context_sha256 VARCHAR(64);
ALTER TABLE chat_route_logs ADD CONSTRAINT ck_chat_route_logs_context_sha256
    CHECK (context_sha256 IS NULL OR context_sha256 ~ '^[0-9a-f]{64}$');
