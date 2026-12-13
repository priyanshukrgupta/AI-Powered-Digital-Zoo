ALTER TABLE outbox_events ADD COLUMN operation_key VARCHAR(120), ADD COLUMN request_hash BINARY(32), ADD UNIQUE KEY uq_document_operation(aggregate_id,document_type,operation_key);
