package org.alexdev.kepler.dao.mysql;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class CreditItemRedemptionTest {
    private Connection connection;
    private String url;

    @BeforeEach
    void setUp() throws SQLException {
        url = "jdbc:h2:mem:credit-redemption-" + UUID.randomUUID() + ";MODE=MariaDB;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000";
        connection = openConnection();
        execute("CREATE TABLE items_definitions (id INT PRIMARY KEY, sprite VARCHAR(150), behaviour VARCHAR(150))");
        execute("CREATE TABLE items (id INT PRIMARY KEY, user_id INT, room_id INT, definition_id INT)");
        execute("CREATE TABLE items_teleporter_links (item_id INT, linked_id INT)");
        execute("CREATE TABLE users (id INT PRIMARY KEY, credits INT NOT NULL)");
        execute("INSERT INTO items_definitions VALUES (1, 'CF_50_goldbar', 'REDEEMABLE'), (2, 'CF_600_goldbar', 'SOLID,REDEEMABLE')");
        execute("INSERT INTO items VALUES (11, 7, 9, 1)");
        execute("INSERT INTO items_teleporter_links VALUES (11, 12), (12, 11), (13, 14)");
        execute("INSERT INTO users VALUES (7, 100), (8, 200)");
    }

    @AfterEach
    void tearDown() throws SQLException {
        execute("DROP ALL OBJECTS");
        connection.close();
    }

    @ParameterizedTest
    @ValueSource(ints = {50, 600})
    void redeemsCurrentDefinitionAmountAndCleansOnlyItsLinks(int amount) throws SQLException {
        int definition = amount == 50 ? 1 : 2;
        execute("UPDATE items SET definition_id = " + definition);

        assertThat(ItemDao.redeemCreditItem(connection, 11, 7, definition)).isEqualTo(100 + amount);
        assertThat(value("SELECT credits FROM users WHERE id = 7")).isEqualTo(100 + amount);
        assertThat(value("SELECT COUNT(*) FROM items")).isZero();
        assertThat(value("SELECT COUNT(*) FROM items_teleporter_links")).isEqualTo(1);
        assertThat(connection.getAutoCommit()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 10})
    void queuedPlacementWithStaleDatabaseRoomCanRedeem(int persistedRoom) throws SQLException {
        // The handler has already resolved the item in the player's live room.
        execute("UPDATE items SET room_id = " + persistedRoom);
        assertThat(redeem()).isEqualTo(150);
        assertThat(value("SELECT COUNT(*) FROM items")).isZero();
        assertThat(value("SELECT credits FROM users WHERE id = 7")).isEqualTo(150);
    }

    @Test
    void repeatedOrMissingItemNeverPaysAgain() throws SQLException {
        assertThat(redeem()).isEqualTo(150);
        assertThat(redeem()).isEqualTo(-1);
        assertThat(ItemDao.redeemCreditItem(connection, 999, 7, 1)).isEqualTo(-1);
        assertThat(value("SELECT credits FROM users WHERE id = 7")).isEqualTo(150);
    }

    @Test
    void simultaneousRedemptionsPayExactlyOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> concurrentRedeem(start));
            var second = executor.submit(() -> concurrentRedeem(start));
            start.countDown();
            assertThat(java.util.List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(150, -1);
        }
        assertThat(value("SELECT credits FROM users WHERE id = 7")).isEqualTo(150);
        assertThat(value("SELECT COUNT(*) FROM items")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CF_0_zero", "CF_-50_negative", "CF_2147483648_overflow", "CF_999999999999999999999_big",
            "CF_50", "CF_50_", "CF_+50_goldbar", "CF_5.0_goldbar", "ordinary_50_item", ""})
    void invalidSpriteNeverConsumesFurnitureOrPays(String sprite) throws SQLException {
        execute("UPDATE items_definitions SET sprite = '" + sprite + "' WHERE id = 1");
        assertRejectedAndIntact();
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE items SET user_id = 8", "UPDATE items SET definition_id = 2",
            "UPDATE items_definitions SET behaviour = '' WHERE id = 1",
            "UPDATE items_definitions SET behaviour = 'NOT_REDEEMABLE' WHERE id = 1",
            "DELETE FROM items_definitions WHERE id = 1"})
    void staleOwnerOrDefinitionCannotRedeem(String change) throws SQLException {
        execute(change);
        assertRejectedAndIntact();
    }

    @Test
    void anotherPlayerCannotRedeemEvenWithARoomControllerPermission() throws SQLException {
        // The DAO authorizes the actual item owner, independent of staff permissions.
        assertThat(ItemDao.redeemCreditItem(connection, 11, 8, 1)).isEqualTo(-1);
        assertThat(value("SELECT credits FROM users WHERE id = 8")).isEqualTo(200);
        assertIntact(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UPDATE users SET credits = 2147483620 WHERE id = 7",
            "UPDATE users SET credits = -1 WHERE id = 7", "DELETE FROM users WHERE id = 7"})
    void invalidWalletRollsBackItemAndLinkDeletion(String change) throws SQLException {
        execute(change);
        assertThat(redeem()).isEqualTo(-1);
        assertThat(value("SELECT COUNT(*) FROM items")).isEqualTo(1);
        assertThat(value("SELECT COUNT(*) FROM items_teleporter_links")).isEqualTo(3);
    }

    @Test
    void failingCreditUpdateRestoresFurnitureAndLinks() throws SQLException {
        execute("ALTER TABLE users ADD CONSTRAINT small_wallet CHECK (credits <= 220)");
        execute("UPDATE items SET definition_id = 2");

        assertThatThrownBy(() -> ItemDao.redeemCreditItem(connection, 11, 7, 2)).isInstanceOf(SQLException.class);
        assertIntact(100);
        assertThat(connection.getAutoCommit()).isTrue();
    }

    @Test
    void failureAfterWalletUpdateRollsBackBothSides() throws SQLException {
        Connection failing = spy(connection);
        doThrow(new SQLException("Commit failed")).doCallRealMethod().when(failing).commit();

        assertThatThrownBy(() -> ItemDao.redeemCreditItem(failing, 11, 7, 1)).hasMessage("Commit failed");
        assertIntact(100);
        verify(failing).rollback();
    }

    @Test
    void zeroAffectedDeletionNeverPays() throws SQLException {
        Connection stale = spy(connection);
        PreparedStatement deletion = mock(PreparedStatement.class);
        doReturn(deletion).when(stale).prepareStatement(
                "DELETE FROM items WHERE id = ? AND user_id = ? AND definition_id = ?");
        when(deletion.executeUpdate()).thenReturn(0);

        assertThat(ItemDao.redeemCreditItem(stale, 11, 7, 1)).isEqualTo(-1);
        assertIntact(100);
        verify(stale).rollback();
    }

    @Test
    void failedRollbackNeverEnablesAutoCommit() throws SQLException {
        Connection failing = mock(Connection.class);
        SQLException queryFailure = new SQLException("Query failed");
        SQLException rollbackFailure = new SQLException("Rollback failed");
        when(failing.getAutoCommit()).thenReturn(true);
        when(failing.prepareStatement(anyString())).thenThrow(queryFailure);
        doThrow(rollbackFailure).when(failing).rollback();

        assertThatThrownBy(() -> ItemDao.redeemCreditItem(failing, 11, 7, 1))
                .isSameAs(queryFailure).hasSuppressedException(rollbackFailure);
        verify(failing, never()).setAutoCommit(true);
        verify(failing, never()).commit();
    }

    private int concurrentRedeem(CountDownLatch start) throws Exception {
        try (Connection other = openConnection()) {
            start.await();
            return ItemDao.redeemCreditItem(other, 11, 7, 1);
        }
    }

    private int redeem() throws SQLException {
        return ItemDao.redeemCreditItem(connection, 11, 7, 1);
    }

    private void assertRejectedAndIntact() throws SQLException {
        assertThat(redeem()).isEqualTo(-1);
        assertIntact(100);
    }

    private void assertIntact(int credits) throws SQLException {
        assertThat(value("SELECT COUNT(*) FROM items")).isEqualTo(1);
        assertThat(value("SELECT COUNT(*) FROM items_teleporter_links")).isEqualTo(3);
        assertThat(value("SELECT credits FROM users WHERE id = 7")).isEqualTo(credits);
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(url, "sa", "");
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private int value(String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getInt(1);
        }
    }
}
