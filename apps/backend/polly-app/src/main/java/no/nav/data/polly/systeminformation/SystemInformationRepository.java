package no.nav.data.polly.systeminformation;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SystemInformationRepository extends JpaRepository<SystemInformation, UUID> {
    Optional<SystemInformation> findBySystemCode(String systemCode);

    @Query(value = "select * from SYSTEM_INFORMATION where jsonb_exists(DATA -> 'supplierIds', cast(:id as text))", nativeQuery = true)
    List<SystemInformation> findBySupplierId(@Param("id") UUID id);

    @Query(value = "select * from SYSTEM_INFORMATION where DATA ->> 'organisationalUnit' = :code", nativeQuery = true)
    List<SystemInformation> findByOrganisationalUnit(@Param("code") String code);
}
