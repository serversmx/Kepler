package org.alexdev.kepler.dao.mysql;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItemDaoTest {
    private Connection conn;

    @BeforeEach
    void setUp() throws SQLException {
        conn = DriverManager.getConnection("jdbc:h2:mem:item-deletion;MODE=MariaDB;DB_CLOSE_DELAY=-1", "sa", "");
        execute("DROP ALL OBJECTS");
        execute("CREATE TABLE items (id INT PRIMARY KEY)");
        // Production has a unique source ID, no foreign keys or cascade.
        execute("CREATE TABLE items_teleporter_links (item_id INT NOT NULL UNIQUE, linked_id INT NOT NULL)");
        execute("INSERT INTO items VALUES (1), (2), (3), (4), (5)");
        execute("INSERT INTO items_teleporter_links VALUES (1, 2), (2, 1), (3, 4), (4, 3)");
    }

    @AfterEach
    void tearDown() throws SQLException {
        conn.close();
    }

    @Test
    void deletingOneTeleporterRemovesBothDirectionsButPreservesItsPartner() throws SQLException {
        ItemDao.deleteItems(conn, List.of(1));

        assertThat(count("items WHERE id = 1")).isZero();
        assertThat(count("items WHERE id = 2")).isEqualTo(1);
        assertThat(count("items_teleporter_links WHERE item_id IN (1, 2)")).isZero();
        assertThat(count("items_teleporter_links WHERE item_id IN (3, 4)")).isEqualTo(2);
        assertThat(conn.getAutoCommit()).isTrue();
    }

    @Test
    void bulkDeletionRemovesEveryAffectedLinkAndOnlyRequestedItems() throws SQLException {
        ItemDao.deleteItems(conn, List.of(1, 2, 3, 5));

        assertThat(count("items")).isEqualTo(1);
        assertThat(count("items WHERE id = 4")).isEqualTo(1);
        assertThat(count("items_teleporter_links")).isZero();
    }

    @Test
    void deletingOrdinaryFurniturePreservesTeleporterPairs() throws SQLException {
        ItemDao.deleteItems(conn, List.of(5));

        assertThat(count("items WHERE id = 5")).isZero();
        assertThat(count("items_teleporter_links")).isEqualTo(4);
    }

    @Test
    void missingAndRepeatedItemIdsAreSafeAndRemoveDanglingReferences() throws SQLException {
        execute("INSERT INTO items_teleporter_links VALUES (99, 5)");

        ItemDao.deleteItems(conn, List.of(99, 99));

        assertThat(count("items")).isEqualTo(5);
        assertThat(count("items_teleporter_links")).isEqualTo(4);
    }

    @Test
    void failedItemDeletionRollsBackAllItemsAndLinkChanges() throws SQLException {
        // Fail the second item DELETE after link cleanup and the first item DELETE ran.
        execute("CREATE TABLE deletion_blocker (item_id INT REFERENCES items(id))");
        execute("INSERT INTO deletion_blocker VALUES (3)");

        assertThatThrownBy(() -> ItemDao.deleteItems(conn, List.of(1, 3)))
                .isInstanceOf(SQLException.class);

        assertThat(count("items")).isEqualTo(5);
        assertThat(count("items_teleporter_links")).isEqualTo(4);
        assertThat(conn.getAutoCommit()).isTrue();
    }

    @Test
    void emptyDeletionDoesNotOpenATransaction() throws SQLException {
        ItemDao.deleteItems(null, List.of());

        assertThat(count("items")).isEqualTo(5);
        assertThat(count("items_teleporter_links")).isEqualTo(4);
    }

    @Test
    void rollbackFailurePreservesTheQueryErrorAndNeverEnablesAutoCommit() throws SQLException {
        Connection failedConnection = mock(Connection.class);
        SQLException queryFailure = new SQLException("Delete failed");
        SQLException rollbackFailure = new SQLException("Rollback failed");
        when(failedConnection.getAutoCommit()).thenReturn(true);
        when(failedConnection.prepareStatement(anyString())).thenThrow(queryFailure);
        doThrow(rollbackFailure).when(failedConnection).rollback();

        assertThatThrownBy(() -> ItemDao.deleteItems(failedConnection, List.of(1)))
                .isSameAs(queryFailure)
                .hasSuppressedException(rollbackFailure);

        verify(failedConnection).rollback();
        verify(failedConnection, never()).commit();
        verify(failedConnection, never()).setAutoCommit(true);
    }

    @Test
    void autoCommitRestoreFailureDoesNotHideTheOriginalQueryError() throws SQLException {
        Connection failedConnection = mock(Connection.class);
        SQLException queryFailure = new SQLException("Delete failed");
        SQLException restoreFailure = new SQLException("Restore failed");
        when(failedConnection.getAutoCommit()).thenReturn(true);
        when(failedConnection.prepareStatement(anyString())).thenThrow(queryFailure);
        doThrow(restoreFailure).when(failedConnection).setAutoCommit(true);

        assertThatThrownBy(() -> ItemDao.deleteItems(failedConnection, List.of(1)))
                .isSameAs(queryFailure)
                .hasSuppressedException(restoreFailure);

        verify(failedConnection).rollback();
        verify(failedConnection, never()).commit();
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = conn.createStatement()) {
            statement.execute(sql);
        }
    }

    private int count(String tableAndWhere) throws SQLException {
        try (Statement statement = conn.createStatement();
             ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + tableAndWhere)) {
            rows.next();
            return rows.getInt(1);
        }
    }
}
