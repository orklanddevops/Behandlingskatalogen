package no.nav.data.polly.mysystems;

import java.util.List;
import java.util.UUID;

public record MySystemsOverview(List<MySystem> systems, List<MyProcess> processes, List<MyParty> parties) {
    public enum Role { ALL, OWNER, ADMINISTRATOR, SUPERUSER, IT_RESOURCE }
    public record SystemRef(String code, String name) {}
    public record ProcessRef(UUID id, int number, String name) {}
    public record MySystem(String code, String name, List<Role> roles) {}
    public record MyProcess(UUID id, int number, String name, String status, List<SystemRef> systems) {}
    public record MyParty(UUID id, String name, List<SystemRef> supplierFor, List<ProcessRef> dataProcessorFor) {}
}
