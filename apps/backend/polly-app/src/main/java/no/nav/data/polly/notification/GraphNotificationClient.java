package no.nav.data.polly.notification;

import com.fasterxml.jackson.databind.*;
import no.nav.data.common.security.azure.*;
import no.nav.data.polly.systeminformation.SystemInformationData.Contact;
import org.springframework.beans.factory.annotation.*;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.util.UriComponentsBuilder;
import java.net.http.HttpClient;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

@Component
public class GraphNotificationClient {
    private final AzureTokenProvider tokens;
    private final AADAuthenticationProperties properties;
    private final ObjectMapper mapper;
    private final RestTemplate http;
    private final boolean enabled;
    @Autowired
    public GraphNotificationClient(AzureTokenProvider tokens,AADAuthenticationProperties properties,ObjectMapper mapper,
                                   @Value("${polly.notifications.enabled:true}") boolean enabled) {
        this(tokens,properties,mapper,enabled,client());
    }
    public GraphNotificationClient(AzureTokenProvider tokens,AADAuthenticationProperties properties,ObjectMapper mapper,
                                   boolean enabled,RestTemplate http) {
        this.tokens=tokens;this.properties=properties;this.mapper=mapper;this.enabled=enabled;this.http=http;
    }
    private static RestTemplate client() {
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory=new JdkClientHttpRequestFactory(client);factory.setReadTimeout(Duration.ofSeconds(20));
        return new RestTemplate(factory);
    }
    public boolean configured() {
        return enabled && directoryConfigured();
    }
    private boolean directoryConfigured() {
        return properties.getClientId()!=null && !properties.getClientId().isBlank()
                && properties.getClientSecret()!=null && !properties.getClientSecret().isBlank();
    }
    public String fingerprint() {
        try {
            // Detect credential rotation without storing or exposing credentials.
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                (properties.getClientId()+"\n"+properties.getClientSecret()+"\n"+properties.getWellKnown()).getBytes(StandardCharsets.UTF_8)));
        } catch(java.security.NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }
    public static boolean email(String value) {
        return value!=null && value.length()<=254 && value.matches("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}");
    }
    public static boolean internal(String value) {
        return email(value) && value.toLowerCase(Locale.ROOT).endsWith("@orkland.kommune.no");
    }
    private URI uri(String path,Map<String,String> vars) {
        return UriComponentsBuilder.fromUriString("https://graph.microsoft.com/v1.0/"+path).encode().buildAndExpand(vars).toUri();
    }
    private HttpHeaders headers() {
        var headers=new HttpHeaders();headers.setBearerAuth(tokens.getApplicationTokenForResource("https://graph.microsoft.com/.default"));
        headers.setContentType(MediaType.APPLICATION_JSON);return headers;
    }
    public Optional<Contact> person(UUID id) {
        if(!directoryConfigured()) throw new DirectoryFailure();
        try {
            var uri=uri("users/{id}?$select=id,displayName,mail,userPrincipalName,accountEnabled,userType",Map.of("id",id.toString()));
            var response=http.exchange(uri,HttpMethod.GET,new HttpEntity<>(headers()),String.class);
            JsonNode user=mapper.readTree(response.getBody());
            if(user==null || !id.toString().equalsIgnoreCase(user.path("id").asText())
                    || !user.path("accountEnabled").isBoolean()) throw new DirectoryFailure();
            if(!user.path("accountEnabled").asBoolean() || !"Member".equals(user.path("userType").asText())) return Optional.empty();
            String name=user.path("displayName").asText("");
            if(name.isBlank()) throw new DirectoryFailure();
            String mail=user.path("mail").asText("");
            if(mail.isBlank()) mail=user.path("userPrincipalName").asText("");
            return Optional.of(new Contact(id.toString(),name,mail));
        } catch(HttpClientErrorException.NotFound error) { return Optional.empty(); }
        catch(Exception error) { throw new DirectoryFailure(); }
    }
    public void send(TaskConfiguration config,String to,String subject,String html) {
        if(!configured() || !internal(to) || !internal(config.senderAddress())) throw new MailFailure(false);
        boolean attempted=false;
        try {
            var message=mapper.createObjectNode();
            message.put("subject",subject);
            message.putObject("body").put("contentType","HTML").put("content",html);
            message.putArray("toRecipients").addObject().putObject("emailAddress").put("address",to);
            message.putObject("from").putObject("emailAddress").put("address",config.senderAddress()).put("name",config.senderName());
            if(!config.replyTo().isBlank()) message.putArray("replyTo").addObject().putObject("emailAddress").put("address",config.replyTo());
            var body=mapper.createObjectNode().put("saveToSentItems",true);body.set("message",message);
            var headers=headers();attempted=true;
            var response=http.exchange(uri("users/{sender}/sendMail",Map.of("sender",config.senderAddress())),
                    HttpMethod.POST,new HttpEntity<>(mapper.writeValueAsString(body),headers),String.class);
            if(response.getStatusCode()!=HttpStatus.ACCEPTED) throw new MailFailure(true);
        } catch(HttpClientErrorException error) { throw new MailFailure(false); }
        catch(MailFailure error) { throw error; }
        catch(Exception error) { throw new MailFailure(attempted); }
    }
    public static class DirectoryFailure extends RuntimeException {
        public DirectoryFailure() { super("Ansattoppslaget er utilgjengelig. Kontroller Graph-lesetilgang og forbindelse."); }
    }
    public static class MailFailure extends RuntimeException {
        public final boolean uncertain;
        public MailFailure(boolean uncertain) { super("Graph-utsending feilet. Kontroller oppsett og tilgang.");this.uncertain=uncertain; }
    }
}
