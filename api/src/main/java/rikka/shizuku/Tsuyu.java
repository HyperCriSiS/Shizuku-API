package rikka.shizuku;

import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import moe.shizuku.server.ITsuyuEventListener;
import moe.shizuku.server.ITsuyuService;

/**
 * Helpers for the Tsuyu extension of the Shizuku API. Values are in {@link TsuyuConstants}.
 * <p>
 * Every method needs the Shizuku binder and the Shizuku permission, as the other calls do. On a
 * server without the extension, {@link #isAvailable()} returns false and the operations return
 * {@link TsuyuConstants#RESULT_UNSUPPORTED}. A call outside of the scopes the user left to the app
 * throws a {@link SecurityException}.
 */
public class Tsuyu {

    /** Gets the events of a stream. Called on a binder thread. */
    public interface EventListener {
        void onEvent(int stream, @NonNull Bundle event);
    }

    /** The service, or null if the server has no Tsuyu extension or the binder is not there. */
    @Nullable
    public static ITsuyuService getService() {
        try {
            IBinder binder = Shizuku.requireService().getTsuyuService();
            return binder != null ? ITsuyuService.Stub.asInterface(binder) : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Whether the server is Tsuyu and gives this app its extension. Never throws. */
    public static boolean isAvailable() {
        return capabilities() != null;
    }

    /** See the CAPABILITY keys, null if not available. Never throws. */
    @Nullable
    public static Bundle capabilities() {
        ITsuyuService service = getService();
        try {
            return service != null ? service.getCapabilities() : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** See the START keys, null if not available. Never throws. */
    @Nullable
    public static Bundle startInfo() {
        ITsuyuService service = getService();
        try {
            return service != null ? service.getStartInfo() : null;
        } catch (Throwable e) {
            return null;
        }
    }

    public static int setAppEnabled(@NonNull String packageName, boolean enabled, int userId, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.setAppEnabled(packageName, enabled, userId, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int setPackagesSuspended(@NonNull String[] packageNames, boolean suspended, int userId, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.setPackagesSuspended(packageNames, suspended, userId, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int forceStop(@NonNull String packageName, int userId, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.forceStop(packageName, userId, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int setAppOpMode(@NonNull String op, @NonNull String packageName, int userId, int mode, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.setAppOpMode(op, packageName, userId, mode, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int grantRuntimePermission(@NonNull String packageName, @NonNull String permission, int userId, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.grantRuntimePermission(packageName, permission, userId, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int revokeRuntimePermission(@NonNull String packageName, @NonNull String permission, int userId, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.revokeRuntimePermission(packageName, permission, userId, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int putSetting(@NonNull String namespace, @NonNull String key, @Nullable String value, int userId, int flags) {
        ITsuyuService s = getService();
        if (s == null) return TsuyuConstants.RESULT_UNSUPPORTED;
        try {
            return s.putSetting(namespace, key, value, userId, flags);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Registers the listener for an EVENT stream.
     *
     * @return the registration to pass to {@link #removeEventListener}, null if the stream is not
     * available on this device or server
     */
    @Nullable
    public static ITsuyuEventListener addEventListener(int stream, @NonNull EventListener listener) {
        ITsuyuService s = getService();
        if (s == null) return null;
        ITsuyuEventListener registration = new ITsuyuEventListener.Stub() {
            @Override
            public void onEvent(int stream, Bundle event) {
                listener.onEvent(stream, event != null ? event : new Bundle());
            }
        };
        try {
            return s.addEventListener(stream, registration) == TsuyuConstants.RESULT_OK ? registration : null;
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    /** Ends a registration of {@link #addEventListener}. Never throws. */
    public static void removeEventListener(int stream, @NonNull ITsuyuEventListener registration) {
        ITsuyuService s = getService();
        try {
            if (s != null) s.removeEventListener(stream, registration);
        } catch (Throwable ignored) {
        }
    }
}
