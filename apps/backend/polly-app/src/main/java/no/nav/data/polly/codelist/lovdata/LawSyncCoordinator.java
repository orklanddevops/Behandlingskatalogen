package no.nav.data.polly.codelist.lovdata;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import javax.sql.DataSource;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class LawSyncCoordinator implements DisposableBean {
    private final LawRepository repository;
    private final LovdataClient client;
    private final DataSource dataSource;
    private final boolean enabled;
    private final int minimumLaws, minimumRegulations;
    private final AtomicBoolean submitted = new AtomicBoolean();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon(true).name("lovdata-sync").factory());

    public LawSyncCoordinator(LawRepository repository, LovdataClient client, DataSource dataSource,
            @Value("${client.lovdata.enabled:true}") boolean enabled,
            @Value("${client.lovdata.minimum-laws:100}") int minimumLaws,
            @Value("${client.lovdata.minimum-regulations:1000}") int minimumRegulations) {
        this.repository=repository; this.client=client; this.dataSource=dataSource; this.enabled=enabled;
        this.minimumLaws=minimumLaws; this.minimumRegulations=minimumRegulations;
    }
    public boolean queued() { return submitted.get(); }
    public boolean enabled() { return enabled; }
    public boolean requestSync() {
        if (!enabled || !submitted.compareAndSet(false,true)) return false;
        try { executor.submit(this::synchronize); }
        catch (RejectedExecutionException error) { submitted.set(false); return false; }
        return true;
    }
    @Scheduled(cron="${client.lovdata.cron:0 0 5 * * *}",zone="Europe/Oslo")
    public void nightly() { requestSync(); }

    @Scheduled(initialDelayString="${client.lovdata.initial-delay:PT1M}",fixedDelayString="PT24H")
    public void initialize() {
        if (enabled && repository.status().lastSuccess()==null) requestSync();
    }

    // Session advisory lock prevents simultaneous snapshot publication across application instances.
    void synchronize() {
        boolean started=false;
        try (var connection=dataSource.getConnection()) {
            connection.setAutoCommit(true);
            boolean locked;
            try (var statement=connection.prepareStatement("select pg_try_advisory_lock(764831901)")) {
                try (var result=statement.executeQuery()) { result.next(); locked=result.getBoolean(1); }
            }
            if (!locked) return;
            try {
                repository.started(); started=true;
                var documents=client.fetchAll();
                repository.publish(documents,minimumLaws,minimumRegulations);
                log.info("Lovdata search snapshot updated: {} documents",documents.size());
            } catch (Exception error) {
                log.warn("Lovdata synchronization failed; previous search snapshot retained",error);
                if (started) {
                    try { repository.failed(); } catch (Exception failure) { log.warn("Could not record Lovdata sync failure",failure); }
                }
            } finally {
                try (var statement=connection.createStatement()) { statement.execute("select pg_advisory_unlock(764831901)"); }
            }
        } catch (Exception error) {
            log.warn("Lovdata synchronization worker or database lock failed",error);
        } finally { submitted.set(false); }
    }
    @Override public void destroy() { executor.shutdownNow(); }
}
