-- Chat telemetry: record the winning model and the pricing version used for cost attribution.
ALTER TABLE chat_route_logs ADD COLUMN llm_model VARCHAR(80);
ALTER TABLE chat_route_logs ADD COLUMN pricing_version VARCHAR(40);
ALTER TABLE chat_route_logs ADD CONSTRAINT ck_chat_route_logs_llm_model
    CHECK (llm_model IS NULL OR llm_provider IS NOT NULL);
ALTER TABLE chat_route_logs ADD CONSTRAINT ck_chat_route_logs_pricing_version
    CHECK (pricing_version IS NULL OR estimated_cost_usd IS NOT NULL);
