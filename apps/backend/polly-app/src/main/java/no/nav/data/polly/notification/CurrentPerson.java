package no.nav.data.polly.notification;
import no.nav.data.common.security.SecurityUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
public final class CurrentPerson {
    private CurrentPerson() {}
    public static UUID id() {
        var user=SecurityUtils.getCurrentUser().orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        try {
            UUID id=UUID.fromString(user.getUserId());
            if(!id.toString().equalsIgnoreCase(user.getUserId())) throw new IllegalArgumentException();
            return id;
        } catch(IllegalArgumentException|NullPointerException error) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Innloggingen mangler gyldig Entra-ID.");
        }
    }
}
