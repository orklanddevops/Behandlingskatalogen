package no.nav.data.polly.codelist.lovdata;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;

@Component
public class LovdataClient {
    private static final String BASE = "https://api.lovdata.no/v1/publicData/get/";
    private final HttpClient http;
    private final LovdataArchiveParser parser;

    @Autowired
    public LovdataClient(LovdataArchiveParser parser) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NEVER).build(), parser);
    }
    LovdataClient(HttpClient http, LovdataArchiveParser parser) { this.http = http; this.parser = parser; }

    public List<LawDocument> fetchAll() throws IOException {
        var result = new ArrayList<LawDocument>();
        result.addAll(parser.parse(download("gjeldende-lover.tar.bz2"), "LAW"));
        result.addAll(parser.parse(download("gjeldende-sentrale-forskrifter.tar.bz2"), "REGULATION"));
        return List.copyOf(result);
    }

    private byte[] download(String filename) throws IOException {
        var request = HttpRequest.newBuilder(URI.create(BASE + filename)).timeout(Duration.ofSeconds(120))
                .header("Accept", "application/octet-stream").GET().build();
        var task = http.sendAsync(request, ignored -> new LimitedBody());
        try {
            var response = task.get(125, TimeUnit.SECONDS);
            if (response.statusCode() != 200) throw new IOException("Lovdata HTTP " + response.statusCode());
            return response.body();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt(); task.cancel(true); throw new IOException("Interrupted", error);
        } catch (ExecutionException | TimeoutException error) {
            task.cancel(true); throw new IOException("Lovdata download failed", error);
        }
    }

    static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> delegate = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private long length;
        private final long limit;
        LimitedBody() { this(64_000_000); }
        LimitedBody(long limit) { this.limit=limit; }
        public CompletionStage<byte[]> getBody() { return delegate.getBody(); }
        public void onSubscribe(Flow.Subscription value) { subscription = value; delegate.onSubscribe(value); }
        public void onNext(List<ByteBuffer> chunks) {
            for (var chunk : chunks) length += chunk.remaining();
            if (length > limit) {
                subscription.cancel(); delegate.onError(new IOException("Response exceeds limits"));
            } else delegate.onNext(chunks);
        }
        public void onError(Throwable error) { delegate.onError(error); }
        public void onComplete() { delegate.onComplete(); }
    }
}
