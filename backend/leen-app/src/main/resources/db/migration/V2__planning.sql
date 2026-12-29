-- Serialize changes to shared definitions even when there is no previous version.
CREATE TABLE definition_lock (scope_name VARCHAR(32) PRIMARY KEY);
INSERT INTO definition_lock(scope_name) VALUES ('product'), ('policy'), ('line'), ('device');

CREATE TABLE reservation (
  work_id BIGINT PRIMARY KEY REFERENCES document(id) ON DELETE CASCADE,
  line_id BIGINT NOT NULL REFERENCES document(id) ON DELETE CASCADE,
  revision_id BIGINT NOT NULL REFERENCES document(id) ON DELETE CASCADE,
  start_day DATE NOT NULL,
  end_day DATE NOT NULL CHECK (end_day >= start_day),
  UNIQUE(line_id, start_day)
);
CREATE INDEX line_end ON reservation(line_id,end_day);
CREATE INDEX doc_definition ON document(kind,title,status);
