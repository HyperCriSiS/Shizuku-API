package rikka.shizuku;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import moe.shizuku.server.IShizukuServiceConnection;

class ShizukuServiceConnection extends IShizukuServiceConnection.Stub {

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private final Set<ServiceConnection> connections = new HashSet<>();
    private final ComponentName componentName;
    private volatile IBinder binder;

    public ShizukuServiceConnection(Shizuku.UserServiceArgs args) {
        this.componentName = args.componentName;
    }

    private volatile boolean dead = false;

    /** Whether it has a service whose end the app still has to hear of. */
    boolean isAlive() {
        return binder != null;
    }

    boolean isDead() {
        return dead;
    }

    public void addConnection(@Nullable ServiceConnection conn) {
        if (conn != null) {
            connections.add(conn);
        }
    }

    /** @return whether it was there */
    public boolean removeConnection(@Nullable ServiceConnection conn) {
        return conn != null && connections.remove(conn);
    }

    boolean hasConnections() {
        return !connections.isEmpty();
    }

    public void clearConnections() {
        connections.clear();
    }

    @Override
    public void connected(IBinder binder) {
        // Hold the binder, or linkToDeath will not work after reference to
        // the binder is dropped
        this.binder = binder;

        MAIN_HANDLER.post(() -> {
                    // A copy: a client may unbind in its callback.
                    for (ServiceConnection conn : new ArrayList<>(connections)) {
                        conn.onServiceConnected(componentName, binder);
                    }
                }
        );

        try {
            binder.linkToDeath(this::died, 0);
        } catch (RemoteException ignored) {
        }
    }

    @Override
    public void died() {
        binder = null;

        if (dead) return;
        dead = true;

        MAIN_HANDLER.post(() -> {
                    // First: a client may bind again in its callback, which must not end up here.
                    List<ServiceConnection> disconnected = new ArrayList<>(connections);
                    connections.clear();
                    ShizukuServiceConnections.remove(this);

                    for (ServiceConnection conn : disconnected) {
                        conn.onServiceDisconnected(componentName);
                    }
                }
        );
    }
}
