package rikka.shizuku;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

class ShizukuServiceConnections {

    private static final Map<String, ShizukuServiceConnection> CACHE = Collections.synchronizedMap(new HashMap<>());
    /** Of removed services that have not ended yet. Nothing else holds them, and then nobody would hear of the end. */
    private static final Set<ShizukuServiceConnection> REMOVED = Collections.synchronizedSet(new HashSet<>());

    private static String key(Shizuku.UserServiceArgs args) {
        return args.tag != null ? args.tag : args.componentName.getClassName();
    }

    @NonNull
    static ShizukuServiceConnection get(Shizuku.UserServiceArgs args) {
        String key = key(args);
        ShizukuServiceConnection connection = CACHE.get(key);

        // One that is dead is about to tell its clients and to forget them.
        if (connection == null || connection.isDead()) {
            connection = new ShizukuServiceConnection(args);
            CACHE.put(key, connection);
        }
        return connection;
    }

    /** The service was removed. The next bind starts another one, which gets a connection of its own. */
    static void serviceRemoved(Shizuku.UserServiceArgs args) {
        ShizukuServiceConnection connection = CACHE.remove(key(args));
        if (connection != null && connection.isAlive()) {
            REMOVED.add(connection);
        }
    }

    static void remove(ShizukuServiceConnection connection) {
        REMOVED.remove(connection);
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, ShizukuServiceConnection> entry : CACHE.entrySet()) {
            if (entry.getValue() == connection) {
                keys.add(entry.getKey());
            }
        }
        for (String key : keys) {
            CACHE.remove(key);
        }
    }
}
