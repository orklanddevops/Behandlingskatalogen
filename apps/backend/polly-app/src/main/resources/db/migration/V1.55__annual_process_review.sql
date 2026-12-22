-- Do not invent a last-reviewed date from creation/modification timestamps.
-- Existing deadlines and all other saved fields, statuses and modification stamps are retained.
UPDATE PROCESS
SET DATA = jsonb_set(DATA, '{nextReviewDate}', to_jsonb(
    (coalesce(nullif(DATA->>'lastReviewedDate', '')::date,
              (CURRENT_TIMESTAMP AT TIME ZONE 'Europe/Oslo')::date) + interval '1 year')::date))
WHERE nullif(DATA->>'nextReviewDate', '') IS NULL;
