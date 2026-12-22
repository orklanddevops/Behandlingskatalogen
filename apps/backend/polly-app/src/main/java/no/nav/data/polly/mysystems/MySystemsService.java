package no.nav.data.polly.mysystems;

import lombok.RequiredArgsConstructor;
import no.nav.data.common.security.SecurityUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MySystemsService {
    private final MySystemsRepository repository;

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public MySystemsOverview get(MySystemsOverview.Role role) {
        var user = SecurityUtils.getCurrentUser().orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Logg inn for å se Mine systemer."));
        UUID id;
        String raw = user.getUserId();
        try {
            id = UUID.fromString(raw);
            if (!id.toString().equalsIgnoreCase(raw)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException | NullPointerException error) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Innloggingen mangler en gyldig Entra-ID. Logg inn på nytt eller kontakt administrator.");
        }
        return repository.load(id, role);
    }
}
