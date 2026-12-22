package no.nav.data.polly.notification;

import no.nav.data.polly.systeminformation.SystemInformationData.Contact;

public record TaskConfiguration(Contact privacyOfficer, String privacyAddress, int revisionIntervalMonths,
                                int reminderDays, String senderAddress, String senderName, String replyTo) {
    public TaskConfiguration {
        privacyAddress = text(privacyAddress); senderAddress = text(senderAddress);
        senderName = text(senderName); replyTo = text(replyTo);
    }
    private static String text(String value) { return value == null ? "" : value.trim(); }
    public static TaskConfiguration defaults() {
        return new TaskConfiguration(null,"",12,30,"","Behandlingskatalogen","");
    }
    public boolean sameTransport(TaskConfiguration other) {
        return senderAddress.equals(other.senderAddress) && senderName.equals(other.senderName) && replyTo.equals(other.replyTo);
    }
}
