package rikka.rish;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public abstract class RishService {

    private static final String TAG = "RishService";

    private static final ConcurrentHashMap<Long, RishHost> HOSTS = new ConcurrentHashMap<>();
    private static final ScheduledThreadPoolExecutor EXPIRY = new ScheduledThreadPoolExecutor(1);

    private static final boolean IS_ROOT = Os.getuid() == 0;

    /** The process of the caller. Its PID alone may belong to another app later. */
    private static long caller() {
        return (long) Binder.getCallingUid() << 32 | Binder.getCallingPid();
    }

    private void createHost(
            String[] args, String[] env, String dir,
            byte tty,
            ParcelFileDescriptor stdin, ParcelFileDescriptor stdout, ParcelFileDescriptor stderr,
            IBinder lifetime) {

        long caller = caller();

        // Termux app set PATH and LD_PRELOAD to Termux's internal path.
        // Adb does not have sufficient permissions to access such places.

        // Under adb, users need to set RISH_PRESERVE_ENV=1 to preserve env.
        // Under root, keep env unless RISH_PRESERVE_ENV=0 is set.

        boolean allowEnv = IS_ROOT;
        for (String e : env) {
            if ("RISH_PRESERVE_ENV=1".equals(e)) {
                allowEnv = true;
                break;
            } else if ("RISH_PRESERVE_ENV=0".equals(e)) {
                allowEnv = false;
                break;
            }
        }
        if (!allowEnv) {
            env = null;
        }

        RishHost host = new RishHost(args, ClientEnv.mark(env, Binder.getCallingUid()), dir, tty, stdin, stdout, stderr);
        WeakReference<RishHost> reference = new WeakReference<>(host);
        host.start(lifetime, () -> EXPIRY.schedule(() -> {
            RishHost expired = reference.get();
            if (expired != null) HOSTS.remove(caller, expired);
        }, 5, TimeUnit.MINUTES));
        HOSTS.put(caller, host);
        Log.d(TAG, "Forked " + host.getPid());
    }

    private void setWindowSize(long size) {
        long caller = caller();

        RishHost host = HOSTS.get(caller);
        if (host == null) {
            Log.d(TAG, "Not existing host created by " + caller);
            return;
        }

        host.setWindowSize(size);
    }

    private int getExitCode() {
        long caller = caller();

        RishHost host = HOSTS.get(caller);
        if (host == null) {
            Log.d(TAG, "Not existing host created by " + caller);
            return -1;
        }

        int result = host.getExitCode();
        if (result != RishHost.EXIT_PENDING && !HOSTS.remove(caller, host)) {
            return -1;
        }
        return result;
    }

    public abstract void enforceCallingPermission(String func);

    public boolean onTransact(int code, @NonNull Parcel data, @Nullable Parcel reply, int flags) {
        if (code == RishConfig.getTransactionCode(RishConfig.TRANSACTION_createHost)) {
            Log.d(TAG, "TRANSACTION_createHost");

            enforceCallingPermission("createHost");
            // An error of the missing library would end the whole service. An exception goes to the caller.
            if (!RishConfig.isLibraryLoaded()) {
                throw new IllegalStateException("The service could not load the library of rish");
            }

            if (reply == null || (flags & IBinder.FLAG_ONEWAY) != 0) {
                return true;
            }

            ParcelFileDescriptor stdin;
            ParcelFileDescriptor stdout;
            ParcelFileDescriptor stderr = null;

            data.enforceInterface(RishConfig.getInterfaceToken());
            byte tty = data.readByte();
            stdin = data.readFileDescriptor();
            stdout = data.readFileDescriptor();
            boolean stderrIsTty = (tty & RishConstants.ATTY_ERR) != 0;
            if (!stderrIsTty) {
                stderr = data.readFileDescriptor();
            }
            String[] args = data.createStringArray();
            String[] env = data.createStringArray();
            String dir = data.readString();
            if (stderrIsTty && (tty & RishConstants.ATTY_OUT) == 0 && data.dataAvail() > 0) {
                stderr = data.readFileDescriptor();
            }
            IBinder lifetime = data.dataAvail() > 0 ? data.readStrongBinder() : null;
            if (args == null || Arrays.asList(args).contains(null)) {
                // Before the files are taken over, which nobody would close then.
                throw new IllegalArgumentException("args");
            }
            createHost(args, env, dir, tty, stdin, stdout, stderr, lifetime);
            reply.writeNoException();
            return true;
        } else if (code == RishConfig.getTransactionCode(RishConfig.TRANSACTION_setWindowSize)) {
            Log.d(TAG, "TRANSACTION_setWindowSize");

            enforceCallingPermission("setWindowSize");

            data.enforceInterface(RishConfig.getInterfaceToken());
            long size = data.readLong();
            setWindowSize(size);
            if (reply != null) {
                reply.writeNoException();
            }
            return true;
        } else if (code == RishConfig.getTransactionCode(RishConfig.TRANSACTION_getExitCode)) {
            Log.d(TAG, "TRANSACTION_getExitCode");

            enforceCallingPermission("getExitCode");

            data.enforceInterface(RishConfig.getInterfaceToken());
            int exitCode = getExitCode();
            if (reply != null) {
                reply.writeNoException();
                reply.writeInt(exitCode);
            }
            return true;
        }
        return false;
    }

}
