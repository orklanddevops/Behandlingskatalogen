package no.nav.data.polly.notification;

import lombok.RequiredArgsConstructor;
import no.nav.data.common.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PersonalNotificationService {
    private final NotificationStore store;
    private final TaskSettingsService settings;
    private final GraphNotificationClient graph;
    public record View(boolean subscribed,boolean available,String email,String message) {}
    public View get(UUID person) {
        var saved=store.preference(person);
        var status=settings.availability();
        String email=saved.email().isBlank()?SecurityUtils.getCurrentUser().map(u->u.getEmail()).orElse(""):saved.email();
        return new View(saved.subscribed(),status.available(),email,status.message());
    }
    @Transactional public View update(UUID person,boolean subscribed) {
        String email=store.preference(person).email();
        if(subscribed) {
            if(!settings.availability().available()) throw new ResponseStatusException(HttpStatus.CONFLICT,"E-postoppsettet er ikke aktivert og bekreftet.");
            email=graph.person(person).filter(contact->GraphNotificationClient.internal(contact.email()))
                    .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Din aktive e-postadresse kunne ikke bekreftes i Entra ID.")).email();
            store.lock();
            if(!settings.availability().available()) throw new ResponseStatusException(HttpStatus.CONFLICT,"E-postoppsettet er endret. Prøv igjen senere.");
        }
        store.preference(person,subscribed,email);
        return get(person);
    }
}
