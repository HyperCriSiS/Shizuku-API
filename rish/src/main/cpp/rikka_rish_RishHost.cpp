#include <jni.h>
#include <unistd.h>
#include <termios.h>
#include <fcntl.h>
#include <cstdlib>
#include <wait.h>
#include <android/log.h>
#include <pthread.h>
#include <memory>
#include "logging.h"
#include "pts.h"

static int setWindowSize(int ptmx, jlong size) {
    static_assert(sizeof(jlong) == sizeof(winsize));
    winsize w = *((winsize *) &size);

    LOGD("setWindowSize %d %d %d %d", w.ws_row, w.ws_col, w.ws_xpixel, w.ws_ypixel);

    if (ioctl(ptmx, TIOCSWINSZ, &w) == -1) {
        PLOGE("ioctl TIOCGWINSZ");
        return -1;
    }
    return 0;
}

// libcore/ojluni/src/main/native/UNIXProcess_md.c

static void *xmalloc(JNIEnv *env, size_t size) {
    void *p = malloc(size);
    if (p == nullptr)
        env->ThrowNew(env->FindClass("java/lang/OutOfMemoryError"), nullptr);
    else
        memset(p, 0, size);
    return p;
}

#define NEW(type, n) ((type *) xmalloc(env, (n) * sizeof(type)))

static const char *getBytes(JNIEnv *env, jbyteArray arr) {
    return arr == nullptr ? nullptr : (const char *) env->GetByteArrayElements(arr, nullptr);
}

static void releaseBytes(JNIEnv *env, jbyteArray arr, const char *parr) {
    if (parr != nullptr)
        env->ReleaseByteArrayElements(arr, (jbyte *) parr, JNI_ABORT);
}

static void initVectorFromBlock(const char **vector, const char *block, int count) {
    int i;
    const char *p;
    for (i = 0, p = block; i < count; i++) {
        /* Invariant: p always points to the start of a C string. */
        vector[i] = p;
        while (*(p++));
    }
    vector[count] = nullptr;
}

static jintArray RishHost_startHost(
        JNIEnv *env, jclass clazz,
        jbyteArray argBlock, jint argc,
        jbyteArray envBlock, jint envc,
        jbyteArray dirBlock,
        jbyte tty,
        jint stdin_read, jint stdout_write, jint stderr_write) {

    bool in_tty = tty & ATTY_IN;
    bool out_tty = tty & ATTY_OUT;
    bool err_tty = tty & ATTY_ERR;

    int ptmx = -1;
    int pty_input = -1;
    int pty_output = -1;
    int stdin_pipe[2]{-1, -1}, stdout_pipe[2]{-1, -1}, stderr_pipe[2]{-1, -1};
    auto close_if_open = [](int fd) {
        if (fd >= 0) close(fd);
    };
    auto cleanup = [&]() {
        for (int fd : {ptmx, pty_input, pty_output, stdin_read, stdout_write, stderr_write,
                       stdin_pipe[0], stdin_pipe[1], stdout_pipe[0], stdout_pipe[1],
                       stderr_pipe[0], stderr_pipe[1]}) {
            close_if_open(fd);
        }
    };
    auto fail = [&](const char *message) -> jintArray {
        cleanup();
        if (!env->ExceptionCheck()) {
            env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), message);
        }
        return nullptr;
    };

    if (err_tty && !out_tty && stderr_write == -1) {
        // Old terminals provide no destination for this mixed TTY configuration.
        stderr_write = open("/dev/null", O_WRONLY | O_CLOEXEC);
        if (stderr_write == -1) return fail("Unable to open the legacy stderr sink");
    }

    if (tty) {
        ptmx = open_ptmx();
        if (ptmx == -1) return fail("Unable to open ptmx");
        if (in_tty) pty_input = fcntl(ptmx, F_DUPFD_CLOEXEC, 3);
        if (out_tty || err_tty) pty_output = fcntl(ptmx, F_DUPFD_CLOEXEC, 3);
        if ((in_tty && pty_input == -1) || ((out_tty || err_tty) && pty_output == -1)) {
            return fail("Unable to duplicate the terminal descriptor");
        }
    }

    if ((!in_tty && pipe2(stdin_pipe, O_CLOEXEC) == -1) ||
        (!out_tty && pipe2(stdout_pipe, O_CLOEXEC) == -1) ||
        (!err_tty && pipe2(stderr_pipe, O_CLOEXEC) == -1)) {
        return fail("Unable to create process pipes");
    }

    std::unique_ptr<const char *, decltype(&free)> argv(NEW(const char *, argc + 2), &free);
    if (!argv) return fail("Unable to allocate arguments");
    std::unique_ptr<const char *, decltype(&free)> envv(
            envc >= 0 ? NEW(const char *, envc + 1) : nullptr, &free);
    if (envc >= 0 && !envv) return fail("Unable to allocate environment");

    const char *pargBlock = argc > 0 ? getBytes(env, argBlock) : nullptr;
    const char *penvBlock = envc > 0 && !env->ExceptionCheck() ? getBytes(env, envBlock) : nullptr;
    const char *pdir = env->ExceptionCheck() ? nullptr : getBytes(env, dirBlock);
    auto release_blocks = [&]() {
        releaseBytes(env, argBlock, pargBlock);
        releaseBytes(env, envBlock, penvBlock);
        releaseBytes(env, dirBlock, pdir);
    };
    if (env->ExceptionCheck()) {
        release_blocks();
        return fail("Unable to read process arguments");
    }
    argv.get()[0] = "/system/bin/sh";
    initVectorFromBlock(argv.get() + 1, pargBlock, argc);
    if (envv) initVectorFromBlock(envv.get(), penvBlock, envc);

    auto result = env->NewIntArray(2);
    if (result == nullptr) {
        release_blocks();
        return fail("Unable to allocate process result");
    }

    jint pid = fork();
    if (pid == -1) {
        release_blocks();
        return fail("Unable to fork");
    }

    if (pid > 0) {
        release_blocks();
        close_if_open(stdin_pipe[0]);
        close_if_open(stdout_pipe[1]);
        close_if_open(stderr_pipe[1]);

        bool started = transfer_async(stdin_read, in_tty ? pty_input : stdin_pipe[1]);
        started = transfer_async(out_tty ? pty_output : stdout_pipe[0], stdout_write) && started;
        if (!out_tty || !err_tty) {
            started = transfer_async(err_tty ? pty_output : stderr_pipe[0], stderr_write) && started;
        }
        if (!started) {
            // The child has not been reaped, so its PID cannot belong to another process.
            kill(pid, SIGKILL);
            TEMP_FAILURE_RETRY(waitpid(pid, nullptr, 0));
            close_if_open(ptmx);
            env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "Unable to start host relays");
            return nullptr;
        }

        jint descriptors[] = {pid, ptmx};
        env->SetIntArrayRegion(result, 0, 2, descriptors);
        return result;
    } else {
        if (setsid() < 0) {
            PLOGE("setsid");
            _exit(1);
        }

        if (pdir) {
            LOGD("attempt to chdir %s", pdir);

            if (access(pdir, X_OK) == 0) {
                if (chdir(pdir) == -1) {
                    PLOGE("chdir %s", pdir);
                } else {
                    LOGD("chdir %s", pdir);
                }
            } else {
                PLOGE("access %s", pdir);
            }
        }

        int pts = -1;
        if (tty) {
            char pts_slave[PATH_MAX]{0};
            if (ptsname_r(ptmx, pts_slave, PATH_MAX - 1) == -1) {
                PLOGE("ptsname_r");
                _exit(1);
            }

            if ((pts = open(pts_slave, O_RDWR)) == -1) {
                PLOGE("open %s", pts_slave);
            }
            LOGD("pts %d", pts);
        } else {
            LOGD("no need pts");
        }

        if (in_tty && !out_tty && !err_tty && pts != -1) {
            struct termios mode{};
            if (tcgetattr(pts, &mode) == 0) {
                mode.c_lflag &= ~ECHO;
                tcsetattr(pts, TCSANOW, &mode);
            }
        }
        if (dup2(in_tty ? pts : stdin_pipe[0], STDIN_FILENO) == -1 ||
            dup2(out_tty ? pts : stdout_pipe[1], STDOUT_FILENO) == -1 ||
            dup2(err_tty ? pts : stderr_pipe[1], STDERR_FILENO) == -1) {
            _exit(1);
        }

        close_if_open(pts);
        cleanup();
        if (envv) {
            execvpe("/system/bin/sh", (char *const *) argv.get(), (char *const *) envv.get());
        } else {
            execvp("/system/bin/sh", (char *const *) argv.get());
        }
        _exit(127);
    }
}

static void RishHost_setWindowSize(JNIEnv *env, jclass clazz, jint ptmx, jlong size) {
    setWindowSize(ptmx, size);
}

static jboolean RishHost_awaitExit(JNIEnv *, jclass, jint pid) {
    siginfo_t info{};
    if (TEMP_FAILURE_RETRY(waitid(P_PID, pid, &info, WEXITED | WNOWAIT)) == -1) {
        PLOGE("waitid");
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

static void RishHost_terminate(JNIEnv *, jclass, jint pid) {
    siginfo_t info{};
    // The host serializes this check with waitpid so it cannot signal a reused PID.
    if (TEMP_FAILURE_RETRY(waitid(P_PID, pid, &info, WEXITED | WNOWAIT | WNOHANG)) == 0 &&
        info.si_pid == 0) {
        kill(pid, SIGKILL);
    }
}

static jint RishHost_waitFor(JNIEnv *env, jclass clazz, jint pid) {
    if (pid < 0)
        return -1;

    int status;
    int w;
    do {
        w = TEMP_FAILURE_RETRY(waitpid(pid, &status, 0));
        if (w == -1) {
            PLOGE("waitpid");
            return -1;
        }

        if (WIFEXITED(status)) {
            LOGD("exited with %d", WEXITSTATUS(status));
            return WEXITSTATUS(status);
        } else if (WIFSIGNALED(status)) {
            LOGD("killed by signal %d", WTERMSIG(status));
            return 128 + WTERMSIG(status);
        }
    } while (!WIFEXITED(status) && !WIFSIGNALED(status));

    return -1;
}

int rikka_rish_RishHost_registerNatives(JNIEnv *env) {
    auto clazz = env->FindClass("rikka/rish/RishHost");
    JNINativeMethod methods[] = {
            {"start",         "([BI[BI[BBIII)[I", (void *) RishHost_startHost},
            {"setWindowSize", "(IJ)V",            (void *) RishHost_setWindowSize},
            {"awaitExit",     "(I)Z",             (void *) RishHost_awaitExit},
            {"waitFor",       "(I)I",             (void *) RishHost_waitFor},
            {"terminate",     "(I)V",             (void *) RishHost_terminate},
    };
    return env->RegisterNatives(clazz, methods, sizeof(methods) / sizeof(methods[0]));
}
