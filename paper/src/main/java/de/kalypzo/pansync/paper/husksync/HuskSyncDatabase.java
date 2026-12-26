package de.kalypzo.pansync.paper.husksync;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;

/** The database HuskSync leaves behind. Only ever read. */
record HuskSyncDatabase(String url, String user, String password, String users, String states) implements HuskSyncSource {

    /** @param config HuskSync's config.yml; without it there is nothing to import */
    static HuskSyncDatabase from(Path config) {
        if (!Files.exists(config)) throw new IllegalArgumentException("Hier liegt keine HuskSync-Config: " + config);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(config.toFile());
        String type = yaml.getString("database.type");
        if (!"POSTGRES".equalsIgnoreCase(type)) {
            throw new IllegalArgumentException(config + " nennt keine Postgres-Datenbank, sondern: " + type);
        }
        String at = "database.credentials.";
        // As HuskSync puts it together
        String url = "jdbc:postgresql://" + yaml.getString(at + "host") + ":" + yaml.getInt(at + "port") + "/"
                + yaml.getString(at + "database") + yaml.getString(at + "parameters", "");
        return new HuskSyncDatabase(url, yaml.getString(at + "username", ""), yaml.getString(at + "password", ""),
                table(yaml, "users"), table(yaml, "user_data"));
    }

    private static String table(YamlConfiguration yaml, String name) {
        String table = yaml.getString("database.table_names." + name, "husksync_" + name);
        if (!table.matches("\\w+")) throw new IllegalArgumentException("Kein Tabellenname: " + table);
        return table;
    }

    @Override
    public int read(Consumer<HuskSyncRow> each) throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        properties.setProperty("loginTimeout", "10");
        properties.setProperty("socketTimeout", "60");
        // Not through DriverManager: it does not see drivers inside a plugin
        try (Connection connection = new org.postgresql.Driver().connect(url, properties)) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false); // one consistent view, and the only way to get the rows in portions
            try (Statement statement = connection.createStatement()) {
                statement.setFetchSize(50);
                try (ResultSet rows = statement.executeQuery("SELECT DISTINCT ON (d.player_uuid) d.player_uuid, u.username,"
                        + " d.version_uuid, d.data FROM " + states + " d JOIN " + users + " u ON u.uuid = d.player_uuid"
                        + " ORDER BY d.player_uuid, d.timestamp DESC")) {
                    while (rows.next()) {
                        each.accept(new HuskSyncRow(rows.getObject(1, UUID.class), rows.getString(2),
                                rows.getObject(3, UUID.class), rows.getBytes(4)));
                    }
                }
                try (ResultSet count = statement.executeQuery("SELECT count(*) FROM " + users + " u WHERE NOT EXISTS"
                        + " (SELECT 1 FROM " + states + " d WHERE d.player_uuid = u.uuid)")) {
                    count.next();
                    return count.getInt(1);
                }
            }
        }
    }

    @Override
    public String toString() {
        return url.replaceAll("\\?.*", ""); // never the password
    }
}
