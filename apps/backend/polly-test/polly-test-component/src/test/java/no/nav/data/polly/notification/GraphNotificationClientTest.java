package no.nav.data.polly.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import no.nav.data.common.security.azure.*;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GraphNotificationClientTest {
    private final UUID id=UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private MockRestServiceServer server;private GraphNotificationClient client;
    private AADAuthenticationProperties properties;
    private final TaskConfiguration config=new TaskConfiguration(null,"",12,30,"sender@orkland.kommune.no","BK","");
    @BeforeEach void setup() {
        var rest=new RestTemplate();server=MockRestServiceServer.bindTo(rest).build();
        var tokens=mock(AzureTokenProvider.class);when(tokens.getApplicationTokenForResource(anyString())).thenReturn("fictional-token");
        properties=new AADAuthenticationProperties();properties.setClientId("app");properties.setClientSecret("private-test-secret");properties.setWellKnown("https://login.example.invalid");
        client=new GraphNotificationClient(tokens,properties,new ObjectMapper(),true,rest);
    }
    @AfterEach void verifyServer() { server.verify(); }
    @Test void sendsWithApplicationTokenThroughFixedGraphHostAndAcceptsOnly202() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("https://graph.microsoft.com/v1.0/users/sender%40orkland.kommune.no/sendMail")))
            .andExpect(method(HttpMethod.POST)).andExpect(header("Authorization","Bearer fictional-token"))
            .andExpect(content().string(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.containsString("saveToSentItems"),org.hamcrest.Matchers.containsString("recipient@orkland.kommune.no"))))
            .andRespond(withStatus(HttpStatus.ACCEPTED));
        client.send(config,"recipient@orkland.kommune.no","Subject","<p>Body</p>");
    }
    @Test void forbidsExternalRecipientsAndDoesNotExposeCredentialsInErrors() {
        assertThatThrownBy(()->client.send(config,"other@example.invalid","Subject","body"))
            .isInstanceOf(GraphNotificationClient.MailFailure.class).hasMessageNotContaining("private-test-secret");
    }
    @Test void disabledAccountsAnd404AreNotMailableAndMissingAccountEnabledIsAnError() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/users/"+id))).andRespond(withSuccess(
            "{\"id\":\""+id+"\",\"accountEnabled\":false,\"userType\":\"Member\",\"displayName\":\"Test\"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/users/"+id))).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/users/"+id))).andRespond(withSuccess("{\"id\":\""+id+"\"}",MediaType.APPLICATION_JSON));
        assertThat(client.person(id)).isEmpty();
        assertThat(client.person(id)).isEmpty();
        assertThatThrownBy(()->client.person(id)).isInstanceOf(GraphNotificationClient.DirectoryFailure.class);
    }
    @Test void transportFailuresAreUncertainAndCredentialChangesInvalidateTheFingerprint() {
        String old=client.fingerprint();properties.setClientSecret("rotated-secret");
        assertThat(client.fingerprint()).isNotEqualTo(old).doesNotContain("rotated-secret");
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/sendMail"))).andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));
        try { client.send(config,"recipient@orkland.kommune.no","Subject","body");fail("Expected failure"); }
        catch(GraphNotificationClient.MailFailure error) { assertThat(error.uncertain).isTrue(); }
    }
}
