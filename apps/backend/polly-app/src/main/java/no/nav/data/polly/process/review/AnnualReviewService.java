package no.nav.data.polly.process.review;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Date;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class AnnualReviewService {
    private final JdbcTemplate jdbc;

    // A single atomic update rechecks the deadline after acquiring row locks. It merges only
    // status/reason into the latest JSON and writes audit history in the same transaction.
    // Human modification stamps are retained, including the recipient of manual revision mail.
    @Transactional
    public int flagOverdue(LocalDate today) {
        return jdbc.update("""
                with changed as (
                    update process set data =
                        jsonb_set(jsonb_set(data, '{status}', '"NEEDS_REVISION"'::jsonb), '{revisionText}',
                          to_jsonb(case when nullif(btrim(data->>'revisionText'), '') is not null then data->>'revisionText'
                            else 'Årlig gjennomgang: Revisjonsfristen ' || (data->>'nextReviewDate') || ' er passert.' end))
                    where nullif(data->>'nextReviewDate', '')::date < ?
                      and coalesce(data->>'status', 'IN_PROGRESS') <> 'NEEDS_REVISION'
                      and coalesce(nullif(data->>'start', '')::date, date '0001-01-01') <= ?
                      and coalesce(nullif(data->>'end', '')::date, date '9999-12-31') >= ?
                    returning process_id, data, created_by, created_date, last_modified_by, last_modified_date
                )
                insert into audit_version (audit_id, action, table_name, table_id, time, user_id, data)
                select gen_random_uuid(), 'UPDATE', 'PROCESS', process_id::text, localtimestamp,
                       'Automatisk årlig gjennomgang',
                       jsonb_build_object('id', process_id, 'data', data, 'createdBy', created_by,
                         'createdDate', created_date, 'lastModifiedBy', last_modified_by,
                         'lastModifiedDate', last_modified_date,
                         'policies', coalesce((select jsonb_agg(jsonb_build_object('id', p.policy_id) order by p.policy_id)
                             from policy p where p.process_id = changed.process_id), '[]'::jsonb))
                from changed
                """, Date.valueOf(today), Date.valueOf(today), Date.valueOf(today));
    }
}
