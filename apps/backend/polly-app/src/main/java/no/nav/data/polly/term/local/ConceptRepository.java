package no.nav.data.polly.term.local;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;

public interface ConceptRepository extends JpaRepository<Concept, UUID> {
    String FILTER = """
            from LOCAL_CONCEPT where
            lower(concat_ws(' ', DATA ->> 'name', DATA ->> 'definition', DATA ->> 'explanation',
                DATA ->> 'examples', DATA ->> 'sources', DATA ->> 'domain', DATA ->> 'owner')) like :query escape '!'
            and (:status = '' or DATA ->> 'status' = :status)
            and (:domain = '' or lower(DATA ->> 'domain') = :domain)
            """;
    @Query(value = "select * " + FILTER + " order by lower(DATA ->> 'name'), ID",
            countQuery = "select count(*) " + FILTER, nativeQuery = true)
    Page<Concept> search(@Param("query") String query, @Param("status") String status,
                        @Param("domain") String domain, Pageable pageable);
}
