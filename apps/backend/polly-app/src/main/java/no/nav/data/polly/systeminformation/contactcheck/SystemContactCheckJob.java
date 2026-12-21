package no.nav.data.polly.systeminformation.contactcheck;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import javax.sql.DataSource;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@Slf4j
public class SystemContactCheckJob implements DisposableBean {
    private final SystemContactCheckService service;
    private final DataSource dataSource;
    private final SystemContactCheckStore store;
    private final AtomicBoolean queued = new AtomicBoolean();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon(true).name("system-contact-check").factory());

    public SystemContactCheckJob(SystemContactCheckService service, DataSource dataSource, SystemContactCheckStore store) {
        this.service = service; this.dataSource = dataSource; this.store = store;
    }
    public boolean queued() { return queued.get(); }
    public boolean request() {
        if (!service.enabled() || !queued.compareAndSet(false, true)) return false;
        try { executor.submit(this::run); }
        catch (RejectedExecutionException error) { queued.set(false); return false; }
        return true;
    }
    @Scheduled(cron="${client.entra-directory.contact-check.cron:0 30 3 * * *}", zone="Europe/Oslo")
    public void nightly() { request(); }

    @Scheduled(initialDelayString="${client.entra-directory.contact-check.initial-delay:PT2M}", fixedDelayString="PT24H")
    public void initialize() {
        if (service.enabled() && store.run().lastSuccess() == null) request();
    }
    void run() {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(true);
            try (var statement = connection.createStatement();
                 var result = statement.executeQuery("select pg_try_advisory_lock(764831902)")) {
                result.next();
                if (!result.getBoolean(1)) return;
            }
            try { service.check(); }
            finally {
                try (var statement = connection.createStatement()) { statement.execute("select pg_advisory_unlock(764831902)"); }
            }
        } catch (Exception error) {
            // Do not log directory responses, credentials or employee details.
            log.warn("System contact check failed; saved responsibilities and previous account states retained");
        } finally { queued.set(false); }
    }
    @Override public void destroy() { executor.shutdownNow(); }
}
