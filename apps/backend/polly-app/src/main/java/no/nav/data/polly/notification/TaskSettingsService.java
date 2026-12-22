package no.nav.data.polly.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;
import no.nav.data.polly.systeminformation.SystemInformationData.Contact;

@Service
@RequiredArgsConstructor
public class TaskSettingsService {
    private final NotificationStore store;
    private final GraphNotificationClient graph;
    public record Save(long version,String privacyOfficerId,String privacyAddress,int revisionIntervalMonths,
                       int reminderDays,String senderAddress,String senderName,String replyTo) {}
    public record View(TaskConfiguration data,long version,boolean credentialsConfigured,boolean available,
                       boolean enabled,boolean failed,boolean verified,UUID testId,boolean canConfirm,Instant testSentAt,Instant confirmedAt) {}
    public record Availability(boolean available,String message) {}
    public boolean verified(NotificationStore.State state) {
        return graph.configured() && !state.failed() && Objects.equals(state.confirmedVersion(),state.mailVersion())
                && Objects.equals(state.confirmedFingerprint(),graph.fingerprint());
    }
    public Availability availability() {
        var state=store.state();
        if(!graph.configured()) return new Availability(false,"Graph-støtte eller applikasjonsinnlogging er ikke konfigurert på serveren.");
        if(state.data().senderAddress().isBlank()) return new Availability(false,"E-postvarsling er ikke satt opp av administrator.");
        if(state.failed()) return new Availability(false,"E-postutsending er satt på pause etter en feil. Administrator må teste oppsettet på nytt.");
        if(!verified(state)) return new Availability(false,"E-postoppsettet avventer test og bekreftelse fra administrator.");
        if(!state.enabled()) return new Availability(false,"E-postvarsling er deaktivert av administrator.");
        return new Availability(true,"Ukentlig oppsummering er tilgjengelig.");
    }
    public View view(UUID actor) {
        var s=store.state();
        boolean confirm=s.testId()!=null && actor.equals(s.testUser()) && Objects.equals(s.testVersion(),s.mailVersion())
                && Objects.equals(s.testFingerprint(),graph.fingerprint()) && s.testSentAt()!=null
                && s.testSentAt().isAfter(Instant.now().minus(Duration.ofHours(24)));
        return new View(s.data(),s.version(),graph.configured(),availability().available(),s.enabled(),s.failed(),verified(s),
                s.testId(),confirm,s.testSentAt(),s.confirmedAt());
    }
    @Transactional
    public View save(Save request,UUID actor) {
        if(request.revisionIntervalMonths()<1 || request.revisionIntervalMonths()>60
                || request.reminderDays()<0 || request.reminderDays()>365) throw bad("Velg 1–60 måneder og 0–365 påminnelsesdager.");
        Contact officer=null;
        String id=request.privacyOfficerId();
        if(id!=null && !id.isBlank()) {
            UUID person;
            try { person=UUID.fromString(id); if(!person.toString().equalsIgnoreCase(id)) throw new IllegalArgumentException(); }
            catch(Exception error) { throw bad("Velg personvernombud fra Entra-søket."); }
            Contact old=store.state().data().privacyOfficer();
            officer=old!=null && person.toString().equalsIgnoreCase(old.id()) ? old
                    : graph.person(person).orElseThrow(()->bad("Personvernombudet må være en aktiv bruker i Entra ID."));
        }
        var data=new TaskConfiguration(officer,request.privacyAddress(),request.revisionIntervalMonths(),
                request.reminderDays(),request.senderAddress(),request.senderName(),request.replyTo());
        if(!data.privacyAddress().isEmpty() && !GraphNotificationClient.email(data.privacyAddress())) throw bad("Ugyldig funksjonsadresse.");
        if(!data.senderAddress().isEmpty() && !GraphNotificationClient.internal(data.senderAddress())) throw bad("Avsender må være en gyldig adresse i Orkland kommune.");
        if(!data.replyTo().isEmpty() && !GraphNotificationClient.email(data.replyTo())) throw bad("Ugyldig svaradresse.");
        if(data.senderName().length()>160 || data.senderName().contains("\r") || data.senderName().contains("\n")) throw bad("Ugyldig avsendernavn.");
        store.save(data,request.version(),actor.toString());
        return view(actor);
    }
    public View test(UUID actor) {
        var state=store.state();
        if(!graph.configured() || !GraphNotificationClient.internal(state.data().senderAddress()))
            throw bad("Lagre avsender og konfigurer Graph-applikasjonen før test.");
        no.nav.data.polly.systeminformation.SystemInformationData.Contact recipient;
        try {
            recipient=graph.person(actor).filter(p->GraphNotificationClient.internal(p.email()))
                .orElseThrow(()->bad("Din aktive e-postadresse i Entra ID kunne ikke bekreftes."));
        } catch(GraphNotificationClient.DirectoryFailure error) {
            store.pause();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,error.getMessage());
        }
        String fingerprint=graph.fingerprint();
        UUID test=UUID.randomUUID();
        try {
            graph.send(state.data(),recipient.email(),"Test av e-postvarsling – "+test.toString().substring(0,8),
                    "<p>Dette er en test fra Behandlingskatalogen.</p><p>Gå tilbake til Innstillinger og bekreft mottak hvis denne meldingen er kommet frem.</p>");
        } catch(GraphNotificationClient.MailFailure error) { store.pause(); throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,error.getMessage()); }
        if(!Objects.equals(fingerprint,graph.fingerprint())) throw NotificationStore.conflict();
        store.recordTest(state,test,actor,fingerprint);
        return view(actor);
    }
    @Transactional public View confirm(UUID test,UUID actor) {
        if(!graph.configured()) throw bad("Graph er ikke konfigurert.");
        store.confirm(test,actor,graph.fingerprint());
        return view(actor);
    }
    @Transactional public View enable(boolean enabled,UUID actor) {
        store.lock();
        if(enabled && !verified(store.state())) throw NotificationStore.conflict();
        store.enable(enabled,actor.toString());
        return view(actor);
    }
    private static ResponseStatusException bad(String text) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,text); }
}
