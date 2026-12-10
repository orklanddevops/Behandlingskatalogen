package no.nav.data.polly.term.local;

import io.hypersistence.utils.hibernate.type.json.JsonBinaryType;
import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import no.nav.data.common.auditing.domain.Auditable;
import org.hibernate.annotations.Type;
import java.util.UUID;

@Data
@EqualsAndHashCode(callSuper = false)
@Entity
@Table(name = "LOCAL_CONCEPT")
public class Concept extends Auditable {
    @Id
    private UUID id;
    @Column(name = "SOURCE_URI", unique = true)
    private String sourceUri;
    @Type(JsonBinaryType.class)
    @Column(name = "IMPORT_ORIGIN")
    private no.nav.data.polly.term.importer.ConceptOrigin origin;

    @Version
    @Column(nullable = false)
    private Long version;
    @Type(JsonBinaryType.class)
    @Column(nullable = false)
    private ConceptData data;
}
