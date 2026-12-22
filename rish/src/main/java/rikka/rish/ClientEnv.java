package rikka.rish;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Marks the processes that an app starts through the server. Their children inherit the mark, so the server
 * finds them once the app loses its access. An app can take the mark out for what it starts itself, so this is
 * no protection against one that wants to hide a process.
 */
public final class ClientEnv {

    /** The environment variable that holds the UID of the app. */
    public static final String UID = "TSUYU_CLIENT_UID";

    private ClientEnv() {
    }

    /** @param env what the app passed, null for the environment of the server */
    public static String[] mark(@Nullable String[] env, int uid) {
        List<String> marked = new ArrayList<>();
        if (env == null) {
            for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
                marked.add(entry.getKey() + "=" + entry.getValue());
            }
        } else {
            Collections.addAll(marked, env);
        }
        // An app must not pass for another one.
        for (int i = marked.size() - 1; i >= 0; i--) {
            if (marked.get(i).startsWith(UID + "=")) {
                marked.remove(i);
            }
        }
        // First, so that nothing the app passes can push it out.
        marked.add(0, UID + "=" + uid);
        return marked.toArray(new String[0]);
    }
}
