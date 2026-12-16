#include <jni.h>
#include <unistd.h>
#include <termios.h>
#include <fcntl.h>
#include <cstdlib>
#include <android/log.h>
#include <pthread.h>
#include <poll.h>
#include <signal.h>
#include "logging.h"
#include "pts.h"

static pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t output_finished = PTHREAD_COND_INITIALIZER;
static int remaining_outputs;
static int resize_pipe[2] = {-1, -1};
static volatile sig_atomic_t resize_write_fd = -1;
static struct termios old_stdin{};
static int tty_in_raw = 0;

static int64_t getWindowSize(int fd) {
    static_assert(sizeof(jlong) == sizeof(winsize));
    jlong screen_size;

    if (ioctl(fd, TIOCGWINSZ, &screen_size) == -1) {
        PLOGE("ioctl TIOCGWINSZ");
        return 0;
    }

    return screen_size;
}

static jbyte RishTerminal_prepare(JNIEnv *env, jclass clazz) {
    jbyte atty = 0;
    if (isatty(STDIN_FILENO)) atty |= ATTY_IN;
    if (isatty(STDOUT_FILENO)) atty |= ATTY_OUT;
    if (isatty(STDERR_FILENO)) atty |= ATTY_ERR;

    LOGD("istty stdin %d stdout %d stderr %d", (atty & ATTY_IN) ? 1 : 0, (atty & ATTY_OUT) ? 1 : 0,
         (atty & ATTY_ERR) ? 1 : 0);

    return atty;
}

static jint RishTerminal_start(
        JNIEnv *env, jclass clazz, jbyte tty,
        jint stdin_pipe, jint stdout_pipe, jint stderr_pipe) {

    int tty_fd;
    bool in_tty = tty & ATTY_IN;
    bool out_tty = tty & ATTY_OUT;
    bool err_tty = tty & ATTY_ERR;
    if (in_tty) {
        tty_fd = STDIN_FILENO;
    } else if (out_tty) {
        tty_fd = STDOUT_FILENO;
    } else if (err_tty) {
        tty_fd = STDERR_FILENO;
    } else {
        tty_fd = -1;
    }

    if (tty_fd != -1 && pipe2(resize_pipe, O_NONBLOCK | O_CLOEXEC) == 0) {
        resize_write_fd = resize_pipe[1];
        struct sigaction action{};
        action.sa_handler = [](int) {
            int saved_errno = errno;
            const char event = 1;
            if (resize_write_fd >= 0) write(resize_write_fd, &event, sizeof(event));
            errno = saved_errno;
        };
        sigemptyset(&action.sa_mask);
        if (sigaction(SIGWINCH, &action, nullptr) == 0) {
            const char event = 1;
            write(resize_pipe[1], &event, sizeof(event));
        } else {
            resize_write_fd = -1;
        }
    }

    if (tty == ATTY_ALL && make_tty_raw(tty_fd, old_stdin) == 0) {
        tty_in_raw = 1;
    }

    pthread_mutex_lock(&mutex);
    remaining_outputs = stderr_pipe == -1 ? 1 : 2;
    pthread_mutex_unlock(&mutex);
    auto on_output_finished = [tty_fd]() {
        pthread_mutex_lock(&mutex);
        if (--remaining_outputs == 0) {
            if (tty_in_raw && restore_fd(tty_fd, old_stdin) == 0) tty_in_raw = 0;
            pthread_cond_broadcast(&output_finished);
            if (resize_write_fd >= 0) {
                const char event = 1;
                write(resize_write_fd, &event, sizeof(event));
            }
        }
        pthread_mutex_unlock(&mutex);
    };

    bool started = transfer_async(STDIN_FILENO, stdin_pipe, nullptr, false, true);
    started = transfer_async(stdout_pipe, STDOUT_FILENO, on_output_finished, true, false) && started;
    if (stderr_pipe != -1) {
        started = transfer_async(stderr_pipe, STDERR_FILENO, on_output_finished, true, false) && started;
    }
    if (!started) {
        pthread_mutex_lock(&mutex);
        if (tty_in_raw && restore_fd(tty_fd, old_stdin) == 0) tty_in_raw = 0;
        pthread_mutex_unlock(&mutex);
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "Unable to start terminal relays");
    }
    return resize_write_fd >= 0 ? tty_fd : -1;
}

static jlong RishTerminal_waitForWindowSizeChange(JNIEnv *env, jclass clazz, jint fd) {
    pollfd resize{resize_pipe[0], POLLIN, 0};
    if (TEMP_FAILURE_RETRY(poll(&resize, 1, -1)) <= 0) return -1;

    char events[64];
    while (TEMP_FAILURE_RETRY(read(resize.fd, events, sizeof(events))) > 0) {}

    pthread_mutex_lock(&mutex);
    bool finished = remaining_outputs == 0;
    pthread_mutex_unlock(&mutex);
    return finished ? -1 : (jlong) getWindowSize(fd);
}

static void RishTerminal_waitForProcessExit(JNIEnv *env, jclass clazz) {
    pthread_mutex_lock(&mutex);
    while (remaining_outputs != 0) pthread_cond_wait(&output_finished, &mutex);
    pthread_mutex_unlock(&mutex);
}

int rikka_rish_RishTerminal_registerNatives(JNIEnv *env) {
    auto clazz = env->FindClass("rikka/rish/RishTerminal");
    JNINativeMethod methods[] = {
            {"prepare",                 "()B",     (void *) RishTerminal_prepare},
            {"start",                   "(BIII)I", (void *) RishTerminal_start},
            {"waitForWindowSizeChange", "(I)J",    (void *) RishTerminal_waitForWindowSizeChange},
            {"waitForProcessExit",      "()V",     (void *) RishTerminal_waitForProcessExit},
    };
    return env->RegisterNatives(clazz, methods, sizeof(methods) / sizeof(methods[0]));
}
