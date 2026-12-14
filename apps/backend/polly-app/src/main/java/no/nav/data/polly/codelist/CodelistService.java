package no.nav.data.polly.codelist;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import no.nav.data.integration.eadm.OrganisationChartStore;
import no.nav.data.integration.eadm.OrganisationChartUpdated;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import lombok.extern.slf4j.Slf4j;
import no.nav.data.common.exceptions.CodelistNotFoundException;
import no.nav.data.polly.codelist.domain.Codelist;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.codelist.domain.SystemType;
import no.nav.data.polly.codelist.dto.CodelistRequest;
import no.nav.data.polly.codelist.dto.CodelistRequestValidator;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Lazy(false)
@Component
@RequiredArgsConstructor
public class CodelistService implements ApplicationListener<ApplicationReadyEvent> {

    private final CodelistRepository codelistRepository;
    private final OrganisationChartStore organisationChartStore;
    private final CodelistRequestValidator codelistRequestValidator; // TODO: Avhengighet utover

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public Codelist createSystem(CodelistRequest request) {
        return createAutomatic(ListName.SYSTEM, request);
    }

    @Transactional
    public Codelist createAutomatic(ListName list, CodelistRequest request) {
        String prefix = list.getAutomaticCodePrefix();
        if (prefix == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kodeverket bruker faste eller eksterne ID-er.");
        }
        // Sequence names come exclusively from the enum, never from request text.
        String code;
        do {
            Number number = (Number) entityManager.createNativeQuery("select nextval('" + list.getAutomaticCodeSequence() + "')").getSingleResult();
            code = prefix + "-" + number.longValue();
        } while (codelistRepository.findByListAndCode(list, code).isPresent());

        request.setList(list.name());
        request.setCode(code);
        codelistRequestValidator.validateRequest(List.of(request), false);
        return persistNewEntry(request.convertToCodelist());
    }

    @Transactional
    public Codelist createImportedLaw(CodelistRequest request) {
        request.setList(ListName.NATIONAL_LAW.name());
        codelistRequestValidator.validateRequest(List.of(request), false);
        return persistNewEntry(request.convertToCodelist());
    }

    private Codelist persistNewEntry(Codelist entry) {
        // Insert only: an unexpected collision must never overwrite an existing entry.
        entityManager.persist(entry);
        entityManager.flush();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                CodelistCache.set(entry);
            }
        });
        return entry;
    }

    @Scheduled(initialDelayString = "${codelist.refresh.initial-delay:PT1M}", fixedRateString = "${codelist.refresh.rate:PT1M}")
    @Transactional
    public void refreshCache() {
        log.info("Refreshing codelist cache");
        List<Codelist> allCodelists = codelistRepository.findAll();
        OrganisationCodelists.addMetadata(allCodelists, organisationChartStore.get());
        CodelistCache.init(cache -> allCodelists.forEach(cache::setCode));
    }

    @Transactional
    public List<Codelist> save(List<Codelist> codelists) {
        codelists.forEach(code -> requireManualCategory(code.getList()));
        List<Codelist> saved = codelistRepository.saveAll(codelists);
        saved.forEach(CodelistCache::set);
        return saved;
    }

    // TODO: Snu avhengigheten innover
    @Transactional
    public List<Codelist> update(List<CodelistRequest> requests) {
        requests.forEach(request -> requireManualCategory(request.getListAsListName()));
        List<Codelist> codelists = requests.stream()
                .map(this::updateDescriptionInRepository)
                .collect(Collectors.toList());
        List<Codelist> saved = codelistRepository.saveAll(codelists);
        saved.forEach(CodelistCache::set);
        return saved;
    }

    private Codelist updateDescriptionInRepository(CodelistRequest request) {
        Optional<Codelist> byListAndCode = codelistRepository.findByListAndCode(request.getListAsListName(), request.getCode());
        Assert.isTrue(byListAndCode.isPresent(), "item not found, should be validated");
        Codelist codelist = byListAndCode.get(); // All request are validated at this point
        codelist.setShortName(request.getShortName());
        codelist.setDescription(request.getDescription());
        // Older API clients omit the type when editing names/descriptions.
        if (request.getSystemType() != null) {
            codelist.setSystemType(SystemType.valueOf(request.getSystemType()));
        }
        if (request.isOrganizationNumberProvided() || request.getOrganizationNumber() != null) {
            codelist.setOrganizationNumber(request.getOrganizationNumber());
        }
        return codelist;
    }

    @Transactional
    public void delete(ListName name, String code) {
        requireManualCategory(name);
        Optional<Codelist> toDelete = codelistRepository.findByListAndCode(name, code);
        if (toDelete.isEmpty()) {
            log.warn("Cannot find a codelist to delete with code={} and listName={}", code, name);
            throw new CodelistNotFoundException(String.format("Cannot find a codelist to delete with code=%s and listName=%s", code, name));
        }
        codelistRequestValidator.validateNonImmutableTypeOfCodelist(name);
        codelistRequestValidator.validateCodelistIsNotInUse(name, code);
        codelistRepository.delete(toDelete.get());
        CodelistCache.remove(name, code);
    }

    void evictLawsAfterCommit(List<String> codes) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                codes.forEach(code -> CodelistCache.remove(ListName.NATIONAL_LAW, code));
            }
        });
    }

    private void requireManualCategory(ListName list) {
        if (list != null && list.isOrganisation()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organisasjonskodeverket vedlikeholdes automatisk fra eADM.");
        }
    }

    @EventListener(OrganisationChartUpdated.class)
    public void organisationChartUpdated() {
        refreshCache();
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        log.info("init codelist cache");
        refreshCache();
    }
}