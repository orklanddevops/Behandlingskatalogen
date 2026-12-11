ALTER TABLE codelist ADD COLUMN system_type TEXT;

ALTER TABLE codelist ADD CONSTRAINT codelist_system_type_check
    CHECK (system_type IS NULL OR (
        list_name = 'SYSTEM' AND system_type IN ('APPLICATION', 'SYSTEM', 'SERVICE')
    ));
