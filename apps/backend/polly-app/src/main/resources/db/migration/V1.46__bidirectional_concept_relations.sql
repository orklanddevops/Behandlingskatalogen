-- Complete existing one-way concept relations without replacing metadata.
WITH inverse_relations AS (
    SELECT target.ID,
           jsonb_build_object('targetId', source.ID::text, 'type',
               CASE relation ->> 'type'
                   WHEN 'BROADER' THEN 'NARROWER'
                   WHEN 'NARROWER' THEN 'BROADER'
                   ELSE 'RELATED'
               END) AS relation
    FROM LOCAL_CONCEPT source
    CROSS JOIN LATERAL jsonb_array_elements(source.DATA -> 'relations') relation
    JOIN LOCAL_CONCEPT target ON target.ID::text = relation ->> 'targetId'
    WHERE source.ID <> target.ID
      AND relation ->> 'type' IN ('RELATED', 'BROADER', 'NARROWER')
), combined AS (
    SELECT concept.ID, existing.relation
    FROM LOCAL_CONCEPT concept
    CROSS JOIN LATERAL jsonb_array_elements(concept.DATA -> 'relations') existing(relation)
    UNION
    SELECT ID, relation FROM inverse_relations
), completed AS (
    SELECT ID, jsonb_agg(relation ORDER BY relation ->> 'targetId', relation ->> 'type') AS relations
    FROM combined GROUP BY ID
)
UPDATE LOCAL_CONCEPT concept
SET DATA = jsonb_set(concept.DATA, '{relations}', completed.relations),
    VERSION = concept.VERSION + 1,
    LAST_MODIFIED_BY = 'migration:bidirectional-concept-relations',
    LAST_MODIFIED_DATE = CURRENT_TIMESTAMP
FROM completed
WHERE concept.ID = completed.ID
  AND NOT (concept.DATA -> 'relations' @> completed.relations);
