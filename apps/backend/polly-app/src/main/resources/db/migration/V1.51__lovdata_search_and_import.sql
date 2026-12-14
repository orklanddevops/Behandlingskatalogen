CREATE TABLE lovdata_document (
 document_id TEXT PRIMARY KEY,
 kind TEXT NOT NULL CHECK (kind IN ('LAW','REGULATION')),
 title TEXT NOT NULL, short_title TEXT NOT NULL, url TEXT NOT NULL,
 ministry TEXT NOT NULL, legal_area TEXT NOT NULL,
 date_in_force TEXT NOT NULL, last_changed TEXT NOT NULL, last_corrected TEXT NOT NULL,
 available BOOLEAN NOT NULL DEFAULT TRUE, synchronized_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX lovdata_document_kind ON lovdata_document(kind) WHERE available;

CREATE TABLE lovdata_sync (
 id INTEGER PRIMARY KEY CHECK (id=1), started_at TIMESTAMPTZ, last_success TIMESTAMPTZ,
 last_error TEXT, running BOOLEAN NOT NULL DEFAULT FALSE
);
INSERT INTO lovdata_sync(id) VALUES (1);

CREATE TABLE lovdata_import (
 document_id TEXT PRIMARY KEY REFERENCES lovdata_document(document_id),
 list_name TEXT NOT NULL DEFAULT 'NATIONAL_LAW' CHECK (list_name='NATIONAL_LAW'),
 code TEXT NOT NULL, imported_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 FOREIGN KEY (list_name,code) REFERENCES codelist(list_name,code) ON DELETE CASCADE
);
