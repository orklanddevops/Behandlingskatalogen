package no.nav.data.polly.codelist.lovdata;

import org.junit.jupiter.api.Test;
import javax.sql.DataSource;
import java.io.IOException;
import java.sql.*;
import java.util.List;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class LawSyncCoordinatorTest {
    @Test void failuresRetainSnapshotRecordFailureAndReleaseTheDatabaseLock() throws Exception {
        var repository=mock(LawRepository.class);var client=mock(LovdataClient.class);var source=mock(DataSource.class);
        var connection=mock(Connection.class);var lock=mock(PreparedStatement.class);var result=mock(ResultSet.class);var unlock=mock(Statement.class);
        when(source.getConnection()).thenReturn(connection);when(connection.prepareStatement(anyString())).thenReturn(lock);
        when(lock.executeQuery()).thenReturn(result);when(result.getBoolean(1)).thenReturn(true);when(connection.createStatement()).thenReturn(unlock);
        when(client.fetchAll()).thenThrow(new IOException("Bad archive"));
        var coordinator=new LawSyncCoordinator(repository,client,source,true,1,1);
        try {
            coordinator.synchronize();
            verify(repository).started();verify(repository).failed();verify(repository,never()).publish(anyList(),anyInt(),anyInt());
            verify(unlock).execute("select pg_advisory_unlock(764831901)");
            assertThat(coordinator.queued()).isFalse();
        } finally { coordinator.destroy(); }
    }
    @Test void anotherInstanceHoldingTheLockPreventsDownloadAndDisabledModeMakesNoRequests() throws Exception {
        var repository=mock(LawRepository.class);var client=mock(LovdataClient.class);var source=mock(DataSource.class);
        var connection=mock(Connection.class);var lock=mock(PreparedStatement.class);var result=mock(ResultSet.class);
        when(source.getConnection()).thenReturn(connection);when(connection.prepareStatement(anyString())).thenReturn(lock);
        when(lock.executeQuery()).thenReturn(result);when(result.getBoolean(1)).thenReturn(false);
        var coordinator=new LawSyncCoordinator(repository,client,source,true,1,1);
        var disabled=new LawSyncCoordinator(repository,client,source,false,1,1);
        try {
            coordinator.synchronize();verifyNoInteractions(repository,client);
            assertThat(disabled.requestSync()).isFalse();disabled.initialize();disabled.nightly();
            verifyNoInteractions(repository,client);
        } finally { coordinator.destroy();disabled.destroy(); }
    }
}
