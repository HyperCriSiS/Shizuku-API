#include <jni.h>
#include <unistd.h>
#include <termios.h>
#include <fcntl.h>
#include <cstdlib>
#include <android/log.h>
#include <cerrno>
#include <poll.h>
#include <pthread.h>
#include <signal.h>
#include <new>
#include <sys/sendfile.h>
#include <functional>
#include "logging.h"

int make_tty_raw(int fd, termios &old_termios) {
    struct termios termios{};

    if (tcgetattr(fd, &termios) < 0) {
        PLOGE("tcgetattr");
        return -1;
    }

    old_termios = termios;

    cfmakeraw(&termios);

    if (tcsetattr(fd, TCSANOW, &termios) < 0) {
        PLOGE("tcsetattr");
        return -1;
    }
    return 0;
}

int restore_fd(int fd, const termios &old_termios) {
    if (tcsetattr(fd, TCSANOW, &old_termios) < 0) {
        PLOGE("tcsetattr");
        return -1;
    }
    return 0;
}

/** Whoever shares the terminal can have set it to non-blocking, which is no end of it. */
static bool wait_if_not_ready(int fd, short events) {
    if (errno != EAGAIN && errno != EWOULDBLOCK) return false;
    pollfd p{fd, events, 0};
    return TEMP_FAILURE_RETRY(poll(&p, 1, -1)) > 0;
}

static int write_full(int fd, const void *buf, size_t count) {
    while (count > 0) {
        ssize_t size = write(fd, buf, count < SSIZE_MAX ? count : SSIZE_MAX);
        if (size <= 0) {
            if (size == 0)
                return -1;
            if (errno == EINTR || wait_if_not_ready(fd, POLLOUT))
                continue;
            else
                return -1;
        }
        buf = (const void *) ((uintptr_t) buf + size);
        count -= size;
    }
    return 0;
}

struct transfer_thread_data {
    int in;
    int out;
    bool close_in;
    bool close_out;
    std::function<void()> function;
};

static void transfer(int in, int out, bool close_in, bool close_out, const std::function<void()> &function) {
    char buf[8192];
    ssize_t len;
    while (true) {
        len = TEMP_FAILURE_RETRY(read(in, buf, sizeof(buf)));
        if (len < 0 && wait_if_not_ready(in, POLLIN)) continue;
        if (len <= 0) break;
        if (write_full(out, buf, len) == -1) {
            //PLOGE("write");
            break;
        }
    }
    //PLOGE("read");

    if (close_in) close(in);
    if (close_out) close(out);
    if (function) function();
}

static void *transfer_thread(void *_data) {
    auto data = static_cast<transfer_thread_data *>(_data);
    sigset_t blocked;
    sigemptyset(&blocked);
    sigaddset(&blocked, SIGPIPE);
    pthread_sigmask(SIG_BLOCK, &blocked, nullptr);
    transfer(data->in, data->out, data->close_in, data->close_out, data->function);
    delete data;
    return nullptr;
}

bool transfer_async(int in, int out, const std::function<void()> &function, bool close_in, bool close_out) {
    auto *data = new (std::nothrow) transfer_thread_data{in, out, close_in, close_out, function};
    if (data != nullptr) {
        pthread_attr_t attr;
        int result = pthread_attr_init(&attr);
        if (result == 0) {
            result = pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
            if (result == 0) {
                pthread_t thread;
                result = pthread_create(&thread, &attr, transfer_thread, data);
            }
            pthread_attr_destroy(&attr);
        }
        if (result == 0) return true;
        LOGE("Unable to start relay: %d", result);
        delete data;
    }
    if (close_in && in >= 0) close(in);
    if (close_out && out >= 0) close(out);
    if (function) function();
    return false;
}

int open_ptmx() {
    int fd = open("/dev/ptmx", O_RDWR | O_CLOEXEC);
    if (fd == -1) {
        return -1;
    }

    if (grantpt(fd) == -1) {
        PLOGE("grantpt");
        close(fd);
        return -1;
    }

    if (unlockpt(fd) == -1) {
        PLOGE("unlockpt");
        close(fd);
        return -1;
    }

    return fd;
}
