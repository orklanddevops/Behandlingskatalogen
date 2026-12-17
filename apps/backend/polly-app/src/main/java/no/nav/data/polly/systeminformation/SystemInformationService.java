package no.nav.data.polly.systeminformation;

import lombok.RequiredArgsConstructor;
import no.nav.data.common.exceptions.NotFoundException;
import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.common.security.SecurityUtils;
import no.nav.data.common.security.dto.UserInfo;
import no.nav.data.common.utils.MdcUtils;
import no.nav.data.polly.codelist.CodelistRepository;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.teams.ResourceService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static no.nav.data.polly.systeminformation.SystemInformationData.Contact;

@Service
@RequiredArgsConstructor
public class SystemInformationService {
    private final SystemInformationRepository repository;
    private final CodelistRepository codelists;
    private final ResourceService employees;
    private final no.nav.data.polly.processor.domain.repo.ProcessorRepository processors;

    @Transactional(readOnly = true)
    public SystemInformationResponse get(String code) {
        requireSystem(code);
        return repository.findBySystemCode(code).map(this::response)
                .orElseGet(() -> new SystemInformationResponse(code, null, SystemInformationData.empty(), null, null));
    }

    @Transactional
    public SystemInformationResponse save(String code, SystemInformationRequest request) {
        requireSystem(code);
        var stored = repository.findBySystemCode(code);
        if (!Objects.equals(request.version(), stored.map(SystemInformation::getVersion).orElse(null))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Informasjonen er endret av en annen bruker. Last inn på nytt før du lagrer.");
        }
        String supportUrl = text(request.supportUrl());
        validateUrl(supportUrl, "brukerstøtte");
        String emergencyUrl = text(request.emergencyUrl());
        validateUrl(emergencyUrl, "nødkontakt");
        var old = stored.map(SystemInformation::getData).orElseGet(SystemInformationData::empty);
        var known = knownContacts(old);
        var owner = resolveContact(request.systemOwnerId(), known);
        var admins = resolveContacts(request.administratorIds(), known);
        var superUsers = resolveContacts(request.superUserIds(), known);
        String unit = text(request.organisationalUnit());
        if (!unit.isBlank() && !unit.equals(old.organisationalUnit())
                && codelists.findByListAndCode(ListName.DEPARTMENT, unit).isEmpty()) {
            throw new ValidationException("Den valgte enheten finnes ikke i kodeverket. Velg enhet på nytt.");
        }
        var itResponsibles = resolveItResponsibles(request, old, known);
        var itResponsible = itResponsibles.isEmpty() ? null : itResponsibles.getFirst();
        var technical = request.technical() == null ? old.technical() : new SystemInformationData.Technical(
                resolveContact(request.technical().technicalOperatorId(), known), request.technical().userCount(), text(request.technical().criticality()));
        var economy = request.economy() == null ? old.economy() : request.economy();
        if (economy != null) validateUrl(text(economy.agreementUrl()), "avtale");
        var accessibility = request.accessibility() == null ? old.accessibility() : request.accessibility();
        validateAccessibility(accessibility);
        var supplierIds = request.supplierIds() == null ? old.supplierIds() : request.supplierIds().stream().distinct().toList();
        if (supplierIds != null && supplierIds.stream().anyMatch(id -> !processors.existsById(id))) {
            throw new ValidationException("En valgt leverandør finnes ikke. Velg leverandør på nytt.");
        }
        var documents = request.documents() == null ? old.documents() : request.documents().stream().map(document -> {
            if (document == null || !List.of("HOVEDAVTALE", "ANNEN_AVTALE", "ROS").contains(text(document.type()))
                    || text(document.name()).isBlank() || text(document.url()).isBlank()) {
                throw new ValidationException("Velg dokumenttype og fyll inn dokumentnavn og lenke.");
            }
            validateUrl(text(document.url()), "dokument");
            return new SystemInformationData.SystemDocument(text(document.type()), text(document.name()), text(document.url()));
        }).toList();
        var record = stored.orElseGet(() -> {
            var created = new SystemInformation();
            created.setId(idFor(code));
            created.setSystemCode(code);
            return created;
        });
        String reviewer = SecurityUtils.getCurrentUser().map(UserInfo::getName)
                .filter(name -> name != null && !name.isBlank()).orElseGet(MdcUtils::getUser);
        record.setData(new SystemInformationData(owner, admins, superUsers, old.responsibleTeam(),
                unit, text(request.supportEmail()), supportUrl, text(request.notes()),
                request.markVerified() ? LocalDate.now(ZoneId.of("Europe/Oslo")) : old.lastVerifiedDate(),
                request.markVerified() ? reviewer : old.lastVerifiedBy(),
                text(request.supportPhone()), text(request.emergencyEmail()), emergencyUrl, text(request.emergencyPhone()), itResponsible, technical, economy, accessibility, supplierIds, documents, itResponsibles));
        return response(repository.saveAndFlush(record));
    }

    private void validateAccessibility(SystemInformationData.Accessibility value) {
        if (value == null) return;
        if ("RELEVANT".equals(value.relevance()) && !List.of("web", "app").contains(text(value.solutionType()))) {
            throw new ValidationException("Velg nettløsning eller app.");
        }
        validateAnswers(value.webAnswers(), "web");
        validateAnswers(value.appAnswers(), "app");
    }

    private void validateAnswers(Map<String, String> answers, String type) {
        if (answers == null) return;
        try (var stream = getClass().getResourceAsStream("/wcag-checklists.json")) {
            var ids = new com.fasterxml.jackson.databind.ObjectMapper().readTree(stream).path(type);
            var allowed = new java.util.HashSet<String>();
            ids.forEach(id -> allowed.add(id.asText()));
            if (answers.entrySet().stream().anyMatch(entry -> !allowed.contains(entry.getKey())
                    || !List.of("YES", "NO", "NO_CONTENT", "NOT_CHECKED").contains(text(entry.getValue())))) {
                throw new ValidationException("Sjekklisten inneholder et ugyldig krav eller svar.");
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Kunne ikke laste WCAG-sjekklisten", e);
        }
    }

    private void requireSystem(String code) {
        if (codelists.findByListAndCode(ListName.SYSTEM, code).isEmpty()) {
            throw new NotFoundException("Systemet finnes ikke.");
        }
    }

    private Map<String, Contact> knownContacts(SystemInformationData old) {
        var contacts = new LinkedHashMap<String, Contact>();
        if (old.systemOwner() != null) contacts.put(old.systemOwner().id(), old.systemOwner());
        old.itResponsibles().forEach(contact -> contacts.put(contact.id(), contact));
        if (old.technical() != null && old.technical().technicalOperator() != null) {
            var operator = old.technical().technicalOperator();
            contacts.put(operator.id(), operator);
        }
        old.administrators().forEach(contact -> contacts.put(contact.id(), contact));
        old.superUsers().forEach(contact -> contacts.put(contact.id(), contact));
        return contacts;
    }

    private List<Contact> resolveItResponsibles(SystemInformationRequest request, SystemInformationData old,
            Map<String, Contact> known) {
        if (request.itResponsibleIds() != null) return resolveContacts(request.itResponsibleIds(), known);
        if (request.itResponsibleId() == null) return old.itResponsibles();
        // Older clients can change the first contact without dropping the additional assignments.
        var contacts = new ArrayList<>(old.itResponsibles());
        if (!contacts.isEmpty()) contacts.removeFirst();
        var first = resolveContact(request.itResponsibleId(), known);
        if (first != null) contacts.addFirst(first);
        return contacts.stream().distinct().toList();
    }

    private Contact resolveContact(String rawId, Map<String, Contact> known) {
        String id = text(rawId);
        if (id.isBlank()) return null;
        // Retain saved contacts during a directory outage; only new selections require resolution.
        if (known.containsKey(id)) return known.get(id);
        var user = employees.getResource(id)
                .orElseThrow(() -> new ValidationException("Den valgte personen finnes ikke i ansattregisteret. Søk og velg på nytt."));
        var contact = new Contact(user.getNavIdent(), user.getFullName(), user.getEmail());
        known.put(contact.id(), contact);
        return contact;
    }

    private List<Contact> resolveContacts(List<String> ids, Map<String, Contact> known) {
        var contacts = new ArrayList<Contact>();
        if (ids != null) {
            ids.stream().map(id -> resolveContact(id, known)).filter(Objects::nonNull).distinct().forEach(contacts::add);
        }
        return List.copyOf(contacts);
    }

    private void validateUrl(String url, String label) {
        if (url.isBlank()) return;
        try {
            URI uri = URI.create(url);
            if (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null) return;
        } catch (IllegalArgumentException ignored) {
            // Report the same useful validation message for malformed and unsupported URLs.
        }
        throw new ValidationException("Lenke til " + label + " må være en gyldig http- eller https-adresse.");
    }

    static UUID idFor(String code) {
        return UUID.nameUUIDFromBytes(("system-information:" + code).getBytes(StandardCharsets.UTF_8));
    }

    private static String text(String value) { return value == null ? "" : value.trim(); }

    private SystemInformationResponse response(SystemInformation entity) {
        return new SystemInformationResponse(entity.getSystemCode(), entity.getVersion(), entity.getData(),
                entity.getLastModifiedDate(), entity.getLastModifiedBy());
    }
}
