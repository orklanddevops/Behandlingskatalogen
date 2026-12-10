package no.nav.data.polly.term.local;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.UUID;
import java.util.Collection;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface ConceptRepository extends JpaRepository<Concept, UUID> {
    @Query(value = "select * from LOCAL_CONCEPT where SOURCE_URI = :uri or IMPORT_ORIGIN ->> 'sourceId' = :sourceId limit 1", nativeQuery = true)
    java.util.Optional<Concept> findImported(@Param("uri") String uri, @Param("sourceId") String sourceId);

    // Lock the complete affected set in a stable order before updating either side.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select concept from Concept concept where concept.id in :ids order by concept.id")
    List<Concept> lockRelations(@Param("ids") Collection<UUID> ids);

    @Query(value = """
            select distinct btrim(DATA ->> :field) as suggestion from LOCAL_CONCEPT
            where lower(btrim(DATA ->> :field)) like :query escape '!'
              and (:status = '' or DATA ->> 'status' = :status)
              and (:domain = '' or lower(DATA ->> 'domain') = :domain)
            order by suggestion limit 10
            """, nativeQuery = true)
    List<String> suggest(@Param("field") String field, @Param("query") String query,
                         @Param("status") String status, @Param("domain") String domain);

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
