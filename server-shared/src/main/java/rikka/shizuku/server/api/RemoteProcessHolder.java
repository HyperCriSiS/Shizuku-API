package rikka.shizuku.server.api;

import android.os.Binder;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import moe.shizuku.server.IRemoteProcess;
import rikka.shizuku.server.CallLimit;
import rikka.shizuku.server.util.Logger;
import rikka.shizuku.server.util.ParcelFileDescriptorUtil;

public class RemoteProcessHolder extends IRemoteProcess.Stub {

    private static final Logger LOGGER = new Logger("RemoteProcessHolder");

    /** The commands that end with their owner. */
    private static final Set<RemoteProcessHolder> LINKED = new HashSet<>();

    private final Process process;
    private final IBinder token;
    private final DeathRecipient deathRecipient = this::onOwnerDied;
    private ParcelFileDescriptor in;
    private ParcelFileDescriptor out;

    public RemoteProcessHolder(Process process, IBinder token) {
        this.process = process;
        this.token = token;

        unlinkEnded();
        if (token != null) {
            try {
                token.linkToDeath(deathRecipient, 0);
                synchronized (LINKED) {
                    LINKED.add(this);
                }
            } catch (Throwable e) {
                // The owner died while the process started.
                LOGGER.w(e, "linkToDeath");
                destroy();
            }
        }
    }

    private void onOwnerDied() {
        synchronized (LINKED) {
            LINKED.remove(this);
        }
        try {
            if (alive()) {
                destroy();
                LOGGER.i("destroy process because the owner is dead");
            }
        } catch (Throwable e) {
            LOGGER.w(e, "failed to destroy process");
        }
    }

    /**
     * Lets go of the commands that have ended. The link would keep each of them in memory for as long as its owner lives,
     * and the owner need not ask whether it has ended.
     */
    private static void unlinkEnded() {
        synchronized (LINKED) {
            LINKED.removeIf(holder -> {
                if (holder.alive()) return false;
                try {
                    holder.token.unlinkToDeath(holder.deathRecipient, 0);
                } catch (Throwable e) {
                    // The owner has just died, which ended the link.
                    LOGGER.w(e, "unlinkToDeath");
                }
                return true;
            });
        }
    }

    @Override
    public ParcelFileDescriptor getOutputStream() {
        if (out == null) {
            try {
                out = ParcelFileDescriptorUtil.pipeTo(process.getOutputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return out;
    }

    @Override
    public ParcelFileDescriptor getInputStream() {
        if (in == null) {
            try {
                in = ParcelFileDescriptorUtil.pipeFrom(process.getInputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return in;
    }

    @Override
    public ParcelFileDescriptor getErrorStream() {
        try {
            return ParcelFileDescriptorUtil.pipeFrom(process.getErrorStream());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public int waitFor() {
        int uid = Binder.getCallingUid();
        CallLimit.CALLS.enter(uid);
        try {
            return process.waitFor();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        } finally {
            CallLimit.CALLS.leave(uid);
        }
    }

    @Override
    public int exitValue() {
        return process.exitValue();
    }

    @Override
    public void destroy() {
        process.destroy();
    }

    @Override
    public boolean alive() {
        try {
            this.exitValue();
            return false;
        } catch (IllegalThreadStateException e) {
            return true;
        }
    }

    @Override
    public boolean waitForTimeout(long timeout, String unitName) throws RemoteException {
        int uid = Binder.getCallingUid();
        CallLimit.CALLS.enter(uid);
        try {
            return waitUntil(timeout, unitName);
        } finally {
            CallLimit.CALLS.leave(uid);
        }
    }

    private boolean waitUntil(long timeout, String unitName) {
        TimeUnit unit = TimeUnit.valueOf(unitName);
        long startTime = System.nanoTime();
        long rem = unit.toNanos(timeout);

        do {
            try {
                exitValue();
                return true;
            } catch (IllegalThreadStateException ex) {
                if (rem > 0) {
                    try {
                        Thread.sleep(
                                Math.min(TimeUnit.NANOSECONDS.toMillis(rem) + 1, 100));
                    } catch (InterruptedException e) {
                        throw new IllegalStateException();
                    }
                }
            }
            rem = unit.toNanos(timeout) - (System.nanoTime() - startTime);
        } while (rem > 0);
        return false;
    }
}
