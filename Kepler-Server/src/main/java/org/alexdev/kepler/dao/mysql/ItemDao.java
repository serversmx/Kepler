package org.alexdev.kepler.dao.mysql;

import org.alexdev.kepler.dao.Storage;
import org.alexdev.kepler.game.item.Item;
import org.alexdev.kepler.game.item.base.ItemDefinition;
import org.alexdev.kepler.game.room.RoomData;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

public class ItemDao {
    
    /**
     * Get the item definitions.
     *
     * @return the list of item definitions
     */
    public static Map<Integer, ItemDefinition> getItemDefinitions() {
        Map<Integer, ItemDefinition> definitions = new HashMap<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM items_definitions", sqlConnection);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                ItemDefinition definition = new ItemDefinition(resultSet.getInt("id"), resultSet.getString("sprite"),
                        resultSet.getString("name"), resultSet.getString("description"),
                        resultSet.getString("behaviour"), resultSet.getString("interactor"), resultSet.getDouble("top_height"),
                        resultSet.getInt("length"), resultSet.getInt("width"), resultSet.getString("colour"), resultSet.getString("drink_ids"),
                        resultSet.getBoolean("is_recyclable"), resultSet.getBoolean("is_tradable"));

                definitions.put(definition.getId(), definition);
            }

        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return definitions;
    }


    /**
     * Create new item entry with the definition id, user id and custom data. It will
     * override the current item id with its database id.
     *
     * @param item the item to create
     */
    public static void newItem(Item item) throws SQLException {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet row = null;

        int itemId = 0;

        try {

            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("INSERT INTO items (user_id, definition_id, custom_data) VALUES (?,?,?)", sqlConnection);
            preparedStatement.setInt(1, item.getOwnerId());
            preparedStatement.setInt(2, item.getDefinition().getId());
            preparedStatement.setString(3, item.getCustomData());
            preparedStatement.executeUpdate();

            row = preparedStatement.getGeneratedKeys();

            if (row != null && row.next()) {
                itemId = row.getInt(1);
            }

        } catch (SQLException e) {
            Storage.logError(e);
            throw e;
        } finally {
            Storage.closeSilently(row);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        item.setId(itemId);
    }

    /**
     * Get the inventory list of items.
     *
     * @param userId the id of the user to get the inventory for
     * @return the list of items
     */
    public static List<Item> getInventory(int userId) {
        List<Item> items = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM items WHERE user_id = ? AND room_id = 0 ORDER BY order_id ASC", sqlConnection);
            preparedStatement.setInt(1, userId);
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                Item item = new Item();
                fill(item, resultSet);
                items.add(item);
            }

        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return items;
    }

    /**
     * Get the item by item id
     *
     * @param itemId the id of the item to to get
     * @return the item
     */
    public static Item getItem(int itemId) {
        Item item = null;

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM items WHERE id = ?", sqlConnection);
            preparedStatement.setInt(1, itemId);
            resultSet = preparedStatement.executeQuery();

            if (resultSet.next()) {
                item = new Item();
                fill(item, resultSet);
            }

        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return item;
    }

    /**
     * Get the room list of items.
     *
     * @param roomData the room data instance
     * @return the list of items
     */
    public static List<Item> getRoomItems(RoomData roomData) {
        List<Item> items = new ArrayList<>();

        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("SELECT * FROM items WHERE room_id = ?", sqlConnection);
            preparedStatement.setInt(1, roomData.getId());
            resultSet = preparedStatement.executeQuery();

            while (resultSet.next()) {
                Item item = new Item();
                fill(item, resultSet);
                items.add(item);
            }

        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(resultSet);
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }

        return items;
    }

    /**
     * Delete an entire list of items at once.
     *
     * @param items the list of items
     */
    public static void deleteItems(List<Integer> items) {
        if (items.isEmpty()) {
            return;
        }

        Connection sqlConnection = null;
        try {
            sqlConnection = Storage.getStorage().getConnection();
            deleteItems(sqlConnection, items);
        } catch (Exception e) {
            Storage.logError(e);
        } finally {
            Storage.closeSilently(sqlConnection);
        }
    }

    static void deleteItems(Connection sqlConnection, List<Integer> items) throws SQLException {
        if (items.isEmpty()) {
            return;
        }

        boolean previousAutoCommit = sqlConnection.getAutoCommit();
        sqlConnection.setAutoCommit(false);
        Exception transactionFailure = null;
        boolean rollbackFailed = false;
        try {
            deleteItemRows(sqlConnection, items);
            sqlConnection.commit();
        } catch (SQLException | RuntimeException e) {
            transactionFailure = e;
            try {
                sqlConnection.rollback();
            } catch (SQLException rollbackFailure) {
                e.addSuppressed(rollbackFailure);
                rollbackFailed = true;
            }
            throw e;
        } finally {
            // Enabling auto-commit after a failed rollback could commit partial work.
            // The owning wrapper closes the connection instead.
            if (!rollbackFailed) {
                try {
                    sqlConnection.setAutoCommit(previousAutoCommit);
                } catch (SQLException restoreFailure) {
                    if (transactionFailure != null) {
                        transactionFailure.addSuppressed(restoreFailure);
                    } else {
                        throw restoreFailure;
                    }
                }
            }
        }
    }

    /** Delete references and items inside the caller's transaction. */
    private static void deleteItemRows(Connection sqlConnection, List<Integer> items) throws SQLException {
        try (PreparedStatement deleteLinks = sqlConnection.prepareStatement(
                "DELETE FROM items_teleporter_links WHERE item_id = ? OR linked_id = ?");
             PreparedStatement deleteItems = sqlConnection.prepareStatement("DELETE FROM items WHERE id = ?")) {
            for (Integer itemId : items) {
                // Remove both directions, leaving the surviving teleporter item intact.
                deleteLinks.setInt(1, itemId);
                deleteLinks.setInt(2, itemId);
                deleteLinks.addBatch();
                deleteItems.setInt(1, itemId);
                deleteItems.addBatch();
            }

            deleteLinks.executeBatch();
            deleteItems.executeBatch();
        }
    }

    /** Redeem one owned room item using only its current server-side definition. */
    public static int redeemCreditItem(int itemID, int userID, int definitionID) {
        Connection connection = null;
        try {
            connection = Storage.getStorage().getConnection();
            return redeemCreditItem(connection, itemID, userID, definitionID);
        } catch (Exception e) {
            Storage.logError(e);
            return -1;
        } finally {
            Storage.closeSilently(connection);
        }
    }

    static int redeemCreditItem(Connection connection, int itemID, int userID, int definitionID)
            throws SQLException {
        boolean previousAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        Exception transactionFailure = null;
        boolean rollbackFailed = false;
        try {
            int credits = consumeCreditItem(connection, itemID, userID, definitionID);
            if (credits < 0) {
                rollbackFailed = true;
                connection.rollback();
                rollbackFailed = false;
            } else {
                connection.commit();
            }
            return credits;
        } catch (SQLException | RuntimeException e) {
            transactionFailure = e;
            if (!rollbackFailed) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                    rollbackFailed = true;
                }
            }
            throw e;
        } finally {
            // A failed rollback must never be followed by an implicit commit.
            if (!rollbackFailed) {
                try {
                    connection.setAutoCommit(previousAutoCommit);
                } catch (SQLException restoreFailure) {
                    if (transactionFailure != null) {
                        transactionFailure.addSuppressed(restoreFailure);
                    } else {
                        throw restoreFailure;
                    }
                }
            }
        }
    }

    private static int consumeCreditItem(Connection connection, int itemID, int userID, int definitionID)
            throws SQLException {
        if (itemID <= 0 || userID <= 0 || definitionID <= 0) {
            return -1;
        }

        int amount;
        // Room membership is authorized by the handler's live room item manager. Placement saves
        // are queued, so DB room_id can still be 0 or an old room immediately after placement.
        // Lock current ownership and definition, without flushing or overwriting queued item data.
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT d.sprite, d.behaviour FROM items i JOIN items_definitions d ON d.id = i.definition_id " +
                        "WHERE i.id = ? AND i.user_id = ? AND i.definition_id = ? FOR UPDATE")) {
            query.setInt(1, itemID);
            query.setInt(2, userID);
            query.setInt(3, definitionID);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) {
                    return -1;
                }
                String behaviour = row.getString("behaviour");
                String sprite = row.getString("sprite");
                if (behaviour == null || Arrays.stream(behaviour.split(","))
                        .noneMatch("REDEEMABLE"::equalsIgnoreCase)) {
                    return -1;
                }
                amount = ItemDefinition.parseRedeemCreditValue(sprite);
                if (amount <= 0) {
                    return -1;
                }
            }
        }

        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM items WHERE id = ? AND user_id = ? AND definition_id = ?")) {
            delete.setInt(1, itemID);
            delete.setInt(2, userID);
            delete.setInt(3, definitionID);
            if (delete.executeUpdate() != 1) {
                return -1;
            }
        }
        try (PreparedStatement deleteLinks = connection.prepareStatement(
                "DELETE FROM items_teleporter_links WHERE item_id = ? OR linked_id = ?")) {
            deleteLinks.setInt(1, itemID);
            deleteLinks.setInt(2, itemID);
            deleteLinks.executeUpdate();
        }
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE users SET credits = credits + ? WHERE id = ? AND credits >= 0 AND credits <= ?")) {
            update.setInt(1, amount);
            update.setInt(2, userID);
            update.setInt(3, Integer.MAX_VALUE - amount);
            if (update.executeUpdate() != 1) {
                return -1;
            }
        }
        try (PreparedStatement query = connection.prepareStatement("SELECT credits FROM users WHERE id = ?")) {
            query.setInt(1, userID);
            try (ResultSet row = query.executeQuery()) {
                return row.next() ? row.getInt("credits") : -1;
            }
        }
    }

    /**
     * Update item by item instance.
     *
     * @param item the instance of the item to update it
     */
    public static void updateItem(Item item) {
        updateItems(List.of(item));
    }

    /**
     * Update an entire list of items at once.
     *
     * @param items the list of items
     */
    public static void updateItems(Collection<Item> items) {
        Connection sqlConnection = null;
        PreparedStatement preparedStatement = null;

        try {
            sqlConnection = Storage.getStorage().getConnection();
            preparedStatement = Storage.getStorage().prepare("UPDATE items SET user_id = ?, room_id = ?, definition_id = ?, x = ?, y = ?, z = ?, rotation = ?, wall_position = ?, custom_data = ?, order_id = ?, is_hidden = ? WHERE id = ?", sqlConnection);
            sqlConnection.setAutoCommit(false);

            for (Item item : items) {
                preparedStatement.setInt(1, item.getOwnerId());
                preparedStatement.setInt(2, item.getRoomId());
                preparedStatement.setInt(3, item.getDefinition().getId());
                preparedStatement.setInt(4, item.getPosition().getX());
                preparedStatement.setInt(5, item.getPosition().getY());
                preparedStatement.setDouble(6, item.getPosition().getZ());
                preparedStatement.setInt(7, item.getPosition().getRotation());
                preparedStatement.setString(8, item.getWallPosition());
                preparedStatement.setString(9, item.getCustomData());
                preparedStatement.setInt(10, item.getOrderId());
                preparedStatement.setInt(11, item.isHidden() ? 1 : 0);
                preparedStatement.setLong(12, item.getId());
                preparedStatement.addBatch();
            }

            preparedStatement.executeBatch();
            sqlConnection.commit();

        } catch (Exception e) {
            Storage.logError(e);
            try { if (sqlConnection != null) sqlConnection.rollback(); } catch (Exception ignored) {}
        } finally {
            try { if (sqlConnection != null) sqlConnection.setAutoCommit(true); } catch (Exception ignored) {}
            Storage.closeSilently(preparedStatement);
            Storage.closeSilently(sqlConnection);
        }
    }

    /**
     * Fill item with data retrieved from the SQL query.
     *
     * @param item the item to fill data for
     * @param resultSet the result set returned with the data
     * @throws SQLException an exception if an error happened
     */
    private static void fill(Item item, ResultSet resultSet) throws SQLException {
        item.fill(resultSet.getInt("id"), resultSet.getInt("order_id"), resultSet.getInt("user_id"), resultSet.getInt("room_id"),
                resultSet.getInt("definition_id"), resultSet.getInt("x"), resultSet.getInt("y"),
                resultSet.getDouble("z"), resultSet.getInt("rotation"), resultSet.getString("wall_position"),
                resultSet.getString("custom_data"), resultSet.getBoolean("is_hidden"));
    }
}
