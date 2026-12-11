-- Preserve existing system codes and start after the greatest previously allocated number.
CREATE SEQUENCE system_code_sequence;

WITH existing AS (
    SELECT COALESCE(MAX(SUBSTRING(code FROM 8)::numeric), 0) AS highest
    FROM codelist
    WHERE list_name = 'SYSTEM' AND code ~ '^SYSTEM-[0-9]+$'
)
SELECT setval('system_code_sequence', GREATEST(highest, 1)::bigint, highest >= 1)
FROM existing;
