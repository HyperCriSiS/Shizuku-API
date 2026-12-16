package rikka.rish;

import android.os.Binder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;

import java.io.File;
import java.io.FileDescriptor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class RishTerminal {

    private static final String TAG = "RishTerminal";

    public static int getFd(FileDescriptor[] fileDescriptor, int i) {
        if (fileDescriptor == null) {
            return -1;
        }
        return FileDescriptors.getFd(fileDescriptor[i]);
    }

    public static void closeFd(FileDescriptor[] fileDescriptor, int i) {
        if (fileDescriptor == null) {
            return;
        }
        FileDescriptors.closeSilently(fileDescriptor[i]);
    }

    private final Binder lifetime = new Binder();
    private final String[] argv;
    private final byte tty;
    private FileDescriptor[] stdin;
    private FileDescriptor[] stdout;
    private FileDescriptor[] stderr;
    private int ttyFd = -1;
    private volatile int exitCode;
    private boolean finished;

    public RishTerminal(String[] argv) throws ErrnoException, RemoteException {
        this.argv = argv;
        this.tty = prepare();

        createHost();
    }

    private void createHost() throws ErrnoException, RemoteException {
        Log.d(TAG, "createHost");
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();

        List<String> list = new ArrayList<>();
        for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
            list.add(entry.getKey() + "=" + entry.getValue());
        }
        String[] env = list.toArray(new String[0]);

        String dir = new File("").getAbsolutePath();

        boolean created = false;
        try {
            data.writeInterfaceToken(RishConfig.getInterfaceToken());
            data.writeByte(tty);
            stdin = Os.pipe();
            data.writeFileDescriptor(stdin[0]);
            stdout = Os.pipe();
            data.writeFileDescriptor(stdout[1]);
            boolean stderrIsTty = (tty & RishConstants.ATTY_ERR) != 0;
            boolean stdoutIsTty = (tty & RishConstants.ATTY_OUT) != 0;
            if (!stderrIsTty) {
                stderr = Os.pipe();
                data.writeFileDescriptor(stderr[1]);
            }
            data.writeStringArray(argv);
            data.writeStringArray(env);
            data.writeString(dir);
            if (stderrIsTty && !stdoutIsTty) {
                // Older servers can still read the original createHost fields.
                stderr = Os.pipe();
                data.writeFileDescriptor(stderr[1]);
            }
            data.writeStrongBinder(lifetime);
            transact(RishConfig.TRANSACTION_createHost, data, reply);
            created = true;
        } finally {
            data.recycle();
            reply.recycle();

            closeFd(stdin, 0);
            closeFd(stdout, 1);
            closeFd(stderr, 1);
            if (!created) {
                closeFd(stdin, 1);
                closeFd(stdout, 0);
                closeFd(stderr, 0);
            }
        }
    }

    public void start() {
        Log.d(TAG, "start");

        ttyFd = start(tty, getFd(stdin, 1), getFd(stdout, 0), getFd(stderr, 0));

        if (ttyFd != -1) {
            Thread resize = new Thread(() -> {
                try {
                    while (true) {
                        long size = waitForWindowSizeChange(ttyFd);
                        if (size == -1) return;
                        setWindowSize(size);
                    }
                } catch (RemoteException e) {
                    Log.w(TAG, "Unable to resize the remote terminal", e);
                }
            }, "rish-resize");
            resize.setDaemon(true);
            resize.start();
        }
    }

    private static void transact(int transaction, Parcel data, Parcel reply) throws RemoteException {
        if (!RishConfig.getBinder().transact(RishConfig.getTransactionCode(transaction), data, reply, 0)) {
            throw new RemoteException("Unsupported rish transaction: " + transaction);
        }
        reply.readException();
    }

    private void setWindowSize(long size) throws RemoteException {
        Log.d(TAG, "setWindowSize");

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();

        try {
            data.writeInterfaceToken(RishConfig.getInterfaceToken());
            data.writeLong(size);
            transact(RishConfig.TRANSACTION_setWindowSize, data, reply);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private int requestExitCode() throws RemoteException {
        Log.d(TAG, "requestExitCode");

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();

        try {
            data.writeInterfaceToken(RishConfig.getInterfaceToken());
            transact(RishConfig.TRANSACTION_getExitCode, data, reply);
            return reply.readInt();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    public synchronized int waitFor() {
        if (finished) return exitCode;
        Log.d(TAG, "waitFor");

        waitForProcessExit();
        try {
            int result = requestExitCode();
            while (result == RishHost.EXIT_PENDING || result == Integer.MAX_VALUE) {
                SystemClock.sleep(50);
                result = requestExitCode();
            }
            exitCode = result;
        } catch (Exception e) {
            Log.w(TAG, "Unable to read the remote exit status", e);
            exitCode = -1;
        }
        finished = true;
        return exitCode;
    }

    public int getExitCode() {
        return exitCode;
    }

    private static native byte prepare();

    private static native int start(byte tty, int stdin, int stdout, int stderr);

    private static native long waitForWindowSizeChange(int fd);

    private static native void waitForProcessExit();
}
