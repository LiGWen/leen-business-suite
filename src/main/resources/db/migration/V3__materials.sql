INSERT INTO definition_lock(scope_name) VALUES ('materials');

-- Only purchases originating from a structured component enter raw stock.
CREATE TABLE material_purchase (
    purchase_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    component_id BIGINT NOT NULL REFERENCES document(id) ON DELETE CASCADE
);

-- Manual plans, replacement and rework also retain the original specification.
CREATE TABLE work_recipe (
    work_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
    product_id BIGINT NOT NULL REFERENCES document(id) ON DELETE CASCADE,
    source_reject BIGINT UNIQUE REFERENCES document(id) ON DELETE CASCADE
);
