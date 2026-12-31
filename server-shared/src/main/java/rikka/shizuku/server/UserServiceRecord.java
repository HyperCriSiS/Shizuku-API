package rikka.shizuku.server;

import static rikka.shizuku.ShizukuApiConstants.USER_SERVICE_TRANSACTION_destroy;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteCallbackList;

import java.io.File;
import java.util.UUID;

import moe.shizuku.server.IShizukuServiceConnection;
import rikka.shizuku.server.util.HandlerUtil;
import rikka.shizuku.server.util.Logger;

public abstract class UserServiceRecord {

    private static final long START_CHECK_MILLIS = 500;

    private Runnable startTimeoutCallback;
    private volatile boolean destroyed;

    private class ConnectionList extends RemoteCallbackList<IShizukuServiceConnection> {

        @Override
        public void onCallbackDied(IShizukuServiceConnection callback) {
            removeSelfIfUnused();
        }
    }

    protected static final Logger LOGGER = new Logger("UserServiceRecord");

    private final IBinder.DeathRecipient deathRecipient;
    public final int versionCode;
    public String token;
    /** Names the record in logs and in the environment of its process. Unlike the token it is no secret. */
    public final String id = UUID.randomUUID().toString();
    public volatile IBinder service;
    public final RemoteCallbackList<IShizukuServiceConnection> callbacks = new ConnectionList();
    public boolean daemon;
    public boolean starting;

    public UserServiceRecord(int versionCode, boolean daemon) {
        this.versionCode = versionCode;
        this.token = UUID.randomUUID().toString() + "-" + System.currentTimeMillis();
        this.deathRecipient = () -> {
            LOGGER.v("Binder for service record %s is dead", id);
            removeSelf();
        };
        this.daemon = daemon;
    }

    public void setStartingTimeout(long timeoutMillis) {
        if (starting) {
            LOGGER.w("Service record %s is already starting", id);
            return;
        }

        LOGGER.v("Set starting timeout for service record %s: %d", id, timeoutMillis);

        starting = true;
        startTimeoutCallback = () -> {
            if (starting) {
                LOGGER.w("Service record %s is not started in %d ms", id, timeoutMillis);
                onStartTimeout();
            }
        };
        HandlerUtil.getMainHandler().postDelayed(startTimeoutCallback, timeoutMillis);
    }

    /** Reports a process that ends before it has sent its binder at once, and not only when its time is over. */
    void watchStart(File process) {
        HandlerUtil.getMainHandler().postDelayed(() -> {
            if (service != null || destroyed) return;
            if (process.exists()) {
                watchStart(process);
            } else {
                LOGGER.w("The process of service record %s ended before it was ready", id);
                onStartTimeout();
            }
        }, START_CHECK_MILLIS);
    }

    public void setDaemon(boolean daemon) {
        this.daemon = daemon;
    }

    public void setBinder(IBinder binder) {
        LOGGER.v("Binder received for service record %s", id);

        HandlerUtil.getMainHandler().removeCallbacks(startTimeoutCallback);

        service = binder;

        try {
            binder.linkToDeath(deathRecipient, 0);
        } catch (Throwable tr) {
            // The process has already ended, and nothing else would tell.
            LOGGER.w("linkToDeath %s", id);
            removeSelf();
            return;
        }

        broadcastBinderReceived();
    }

    public void broadcastBinderReceived() {
        LOGGER.v("Broadcast binder received for service record %s", id);

        int count = callbacks.beginBroadcast();
        for (int i = 0; i < count; i++) {
            try {
                callbacks.getBroadcastItem(i).connected(service);
            } catch (Throwable e) {
                LOGGER.w("Failed to call connected %s", id);
            }
        }
        callbacks.finishBroadcast();
    }

    public void broadcastBinderDied() {
        LOGGER.v("Broadcast binder died for service record %s", id);

        int count = callbacks.beginBroadcast();
        for (int i = 0; i < count; i++) {
            try {
                callbacks.getBroadcastItem(i).died();
            } catch (Throwable e) {
                LOGGER.w("Failed to call died %s", id);
            }
        }
        callbacks.finishBroadcast();
    }

    /** What a client that binds finds. */
    enum State { ALIVE, STARTING, DEAD }

    /** @param attached whether the process has sent its binder, which {@code alive} is about */
    static State state(boolean attached, boolean alive, boolean starting) {
        if (attached) return alive ? State.ALIVE : State.DEAD;
        return starting ? State.STARTING : State.DEAD;
    }

    State state() {
        return state(service != null, service != null && service.isBinderAlive(), starting);
    }

    public abstract void removeSelf();

    /** The process of the service never sent its binder. Tells the clients and removes the record. */
    protected abstract void onStartTimeout();

    /** Removes the record if it does not run as a daemon and its last connection is gone. */
    public abstract void removeSelfIfUnused();

    public void destroy() {
        destroyed = true;
        // The start may have failed, or nobody waits for it anymore.
        HandlerUtil.getMainHandler().removeCallbacks(startTimeoutCallback);

        if (service != null) {
            try {
                service.unlinkToDeath(deathRecipient, 0);
            } catch (Throwable tr) {
                // Never linked: the process ended before that.
                LOGGER.w("unlinkToDeath %s", id);
            }
        }

        if (service != null && service.isBinderAlive()) {
            // Not on this thread, which holds the lock of all user services: a process that hangs does not answer.
            new Thread(() -> {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(service.getInterfaceDescriptor());
                    service.transact(USER_SERVICE_TRANSACTION_destroy, data, reply, Binder.FLAG_ONEWAY);
                } catch (Throwable e) {
                    LOGGER.w("Failed to call destroy %s", id);
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }).start();
        } else if (service != null) {
            // A client can have bound after the end of the process and before the server heard of it.
            broadcastBinderDied();
        }

        callbacks.kill();
    }
}
