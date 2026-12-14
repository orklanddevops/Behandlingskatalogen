package no.nav.data.polly.codelist.lovdata;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.Flow;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LovdataClientTest {
    @Test void stopsOversizedResponsesBeforeRetainingTheEntireBody() {
        var body=new LovdataClient.LimitedBody(10);
        var subscription=mock(Flow.Subscription.class);
        body.onSubscribe(subscription);
        body.onNext(List.of(ByteBuffer.wrap(new byte[6])));
        body.onNext(List.of(ByteBuffer.wrap(new byte[6])));
        verify(subscription).cancel();
        assertThatThrownBy(() -> body.getBody().toCompletableFuture().join()).hasCauseInstanceOf(java.io.IOException.class);
    }
    @Test
    @EnabledIfEnvironmentVariable(named="LOVDATA_LIVE_HTTP_TEST",matches="true")
    void downloadsAndParsesBothCurrentPublicArchivesUsingTheProductionHttpClient() throws Exception {
        var result=new LovdataClient(new LovdataArchiveParser()).fetchAll();
        assertThat(result.stream().filter(doc -> doc.kind().equals("LAW")).count()).isGreaterThan(100);
        assertThat(result.stream().filter(doc -> doc.kind().equals("REGULATION")).count()).isGreaterThan(1000);
        assertThat(result.stream().map(LawDocument::id).distinct().count()).isEqualTo(result.size());
    }
}
