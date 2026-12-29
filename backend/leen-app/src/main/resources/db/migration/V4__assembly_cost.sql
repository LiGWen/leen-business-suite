-- An assembly line references an immutable child revision, never the latest product by name.
CREATE TABLE bom_link (
    assembly_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    revision_id BIGINT NOT NULL REFERENCES document(id) ON DELETE CASCADE
);
CREATE INDEX event_material_history ON event_log(action,id);
