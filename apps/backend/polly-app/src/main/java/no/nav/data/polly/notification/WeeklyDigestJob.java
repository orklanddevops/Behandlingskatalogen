package no.nav.data.polly.notification;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.DisposableBean;
import javax.sql.DataSource;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class WeeklyDigestJob implements DisposableBean {
    private final WeeklyDigestService service;
    private final DataSource dataSource;
    private final AtomicBoolean queued=new AtomicBoolean();
    private final ExecutorService executor=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon(true).name("weekly-digest").factory());
    public WeeklyDigestJob(WeeklyDigestService service,DataSource dataSource) { this.service=service;this.dataSource=dataSource; }
    @Scheduled(cron="${polly.notifications.cron:0 0 8 * * MON}",zone="Europe/Oslo")
    public void weekly() { submit(); }
    @Scheduled(initialDelayString="${polly.notifications.initial-delay:PT3M}",fixedDelayString="PT168H")
    public void initialize() { submit(); }
    void submit() {
        if(!queued.compareAndSet(false,true)) return;
        try { executor.submit(this::run); } catch(RejectedExecutionException error) { queued.set(false); }
    }
    void run() {
        try(var connection=dataSource.getConnection()) {
            connection.setAutoCommit(true);
            try(var statement=connection.createStatement();var result=statement.executeQuery("select pg_try_advisory_lock(764831903)")) {
                result.next();if(!result.getBoolean(1)) return;
            }
            try { service.run(); }
            finally { try(var statement=connection.createStatement()) { statement.execute("select pg_advisory_unlock(764831903)"); } }
        } catch(Exception error) { log.warn("Weekly digest worker failed; no automatic retry of claimed deliveries"); }
        finally { queued.set(false); }
    }
    @Override public void destroy() { executor.shutdownNow(); }
}
