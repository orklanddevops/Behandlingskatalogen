package no.nav.data.polly.notification;

import lombok.extern.slf4j.Slf4j;
import no.nav.data.common.security.SecurityProperties;
import no.nav.data.polly.mysystems.MySystemsOverview.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

@Service
@Slf4j
public class WeeklyDigestService {
    private final NotificationStore store;
    private final TaskSettingsService settings;
    private final TaskService tasks;
    private final GraphNotificationClient graph;
    private final SecurityProperties security;
    private final TransactionTemplate transaction;
    public WeeklyDigestService(NotificationStore store,TaskSettingsService settings,TaskService tasks,
                               GraphNotificationClient graph,SecurityProperties security,PlatformTransactionManager manager) {
        this.store=store;this.settings=settings;this.tasks=tasks;this.graph=graph;this.security=security;
        this.transaction=new TransactionTemplate(manager);
    }
    public void run() {
        if(!settings.availability().available()) return;
        LocalDate week=LocalDate.now(ZoneId.of("Europe/Oslo")).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for(UUID person:store.subscribers()) {
            if(Thread.currentThread().isInterrupted() || !settings.availability().available()) break;
            try {
                var open=tasks.forPerson(person,Role.ALL).tasks().stream().filter(TaskService.Task::responsible).toList();
                if(open.isEmpty()) continue;
                // Commit before external I/O: even a timeout, crash or failed later commit cannot send the same week's digest twice.
                if(!store.claim(person,week,open.size())) continue;
                transaction.executeWithoutResult(status->{
                    store.lock();store.lockPreference(person);
                    if(!settings.availability().available() || !store.preference(person).subscribed()) {
                        store.outcome(person,week,"CANCELLED");return;
                    }
                    var recipient=graph.person(person).filter(contact->GraphNotificationClient.internal(contact.email()));
                    if(recipient.isEmpty()) { store.outcome(person,week,"NO_ACTIVE_RECIPIENT");return; }
                    var latest=tasks.forPerson(person,Role.ALL).tasks().stream().filter(TaskService.Task::responsible).toList();
                    if(latest.isEmpty()) { store.outcome(person,week,"NO_TASKS");return; }
                    graph.send(store.state().data(),recipient.get().email(),"Dine oppgaver i Behandlingskatalogen",html(latest));
                    store.outcome(person,week,"ACCEPTED");
                });
            } catch(GraphNotificationClient.MailFailure error) {
                store.outcome(person,week,error.uncertain?"UNCERTAIN":"REJECTED");store.pause();
                log.warn("Weekly digest paused after a Graph sending failure; no automatic retry");break;
            } catch(GraphNotificationClient.DirectoryFailure error) {
                store.outcome(person,week,"DIRECTORY_UNAVAILABLE");store.pause();
                log.warn("Weekly digest paused because recipient lookup is unavailable");break;
            } catch(Exception error) {
                store.outcome(person,week,"FAILED_OR_UNCERTAIN");
                log.warn("Weekly digest attempt failed; no automatic retry for this person and week");
            }
        }
    }
    String html(List<TaskService.Task> entries) {
        String base=security.findBaseUrl().replaceAll("/+$","");
        var html=new StringBuilder("<p>Du har åpne oppgaver i Behandlingskatalogen:</p><ul>");
        for(var task:entries) {
            html.append("<li><a href=\"").append(escape(base+task.href())).append("\">")
                .append(escape(task.title()+" – "+task.target())).append("</a>");
            if(task.dueDate()!=null) html.append(" (frist ").append(escape(task.dueDate().toString())).append(")");
            html.append("</li>");
        }
        return html.append("</ul><p><a href=\"").append(escape(base+"/mine-systemer"))
            .append("\">Åpne Mine oppgaver</a></p><p>Du kan slå av ukentlig oppsummering på Min side.</p>").toString();
    }
    private static String escape(String value) { return HtmlUtils.htmlEscape(value); }
}
