/*
 * Ainux pseudo-terminal bridge.
 *
 * Android's Java API cannot allocate a tty, so the shell is started here with forkpty(3): the child
 * gets the pty slave as stdin/stdout/stderr and a controlling terminal (job control, Ctrl+C,
 * full-screen programs all work), while the app reads and writes the master side through JNI.
 *
 * The child only performs async-signal-safe calls after fork() and immediately execs, which is what
 * makes fork() safe inside a multi-threaded ART process.
 */
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <poll.h>
#include <pty.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

/* read() returns this when the 100 ms poll timed out, so Kotlin can re-check its close flag. */
#define AINUX_READ_TIMEOUT (-2)

static char **to_string_array(JNIEnv *env, jobjectArray array, jsize *out_count) {
    jsize count = (*env)->GetArrayLength(env, array);
    char **result = calloc((size_t) count + 1, sizeof(char *));
    if (result == NULL) return NULL;
    for (jsize i = 0; i < count; i++) {
        jstring value = (jstring) (*env)->GetObjectArrayElement(env, array, i);
        const char *chars = (*env)->GetStringUTFChars(env, value, NULL);
        if (chars == NULL) {
            result[i] = NULL;
        } else {
            result[i] = strdup(chars);
            (*env)->ReleaseStringUTFChars(env, value, chars);
        }
        (*env)->DeleteLocalRef(env, value);
        if (result[i] == NULL) {
            for (jsize j = 0; j < i; j++) free(result[j]);
            free(result);
            return NULL;
        }
    }
    result[count] = NULL;
    *out_count = count;
    return result;
}

static void free_string_array(char **array, jsize count) {
    if (array == NULL) return;
    for (jsize i = 0; i < count; i++) free(array[i]);
    free(array);
}

JNIEXPORT jintArray JNICALL
Java_com_ainux_terminal_PtyJni_spawn(JNIEnv *env, jobject thiz, jobjectArray argv_array,
                                     jobjectArray env_array, jstring cwd_string, jint rows,
                                     jint cols) {
    (void) thiz;
    jsize argc = 0;
    jsize envc = 0;
    char **argv = to_string_array(env, argv_array, &argc);
    char **envp = to_string_array(env, env_array, &envc);
    if (argv == NULL || envp == NULL || argc < 1) {
        free_string_array(argv, argc);
        free_string_array(envp, envc);
        return NULL;
    }

    char *cwd = NULL;
    if (cwd_string != NULL) {
        const char *chars = (*env)->GetStringUTFChars(env, cwd_string, NULL);
        if (chars != NULL) {
            cwd = strdup(chars);
            (*env)->ReleaseStringUTFChars(env, cwd_string, chars);
        }
    }

    struct winsize size;
    memset(&size, 0, sizeof(size));
    size.ws_row = (unsigned short) (rows > 0 ? rows : 24);
    size.ws_col = (unsigned short) (cols > 0 ? cols : 80);

    int master = -1;
    pid_t pid = forkpty(&master, NULL, NULL, &size);
    if (pid < 0) {
        free_string_array(argv, argc);
        free_string_array(envp, envc);
        free(cwd);
        return NULL;
    }

    if (pid == 0) {
        /* Child: forkpty() has already closed the master and made the slave our controlling tty.
           Only async-signal-safe calls until exec. */
        if (cwd != NULL) chdir(cwd);
        /* execve() keeps SIG_IGN dispositions and the inherited signal mask, so restore both. */
        for (int sig = 1; sig < 32; sig++) signal(sig, SIG_DFL);
        sigset_t empty;
        sigemptyset(&empty);
        sigprocmask(SIG_SETMASK, &empty, NULL);
        execve(argv[0], argv, envp);
        _exit(127);
    }

    free_string_array(argv, argc);
    free_string_array(envp, envc);
    free(cwd);

    fcntl(master, F_SETFD, FD_CLOEXEC);
    int flags = fcntl(master, F_GETFL);
    if (flags >= 0) fcntl(master, F_SETFL, flags | O_NONBLOCK);

    jint values[2] = {(jint) master, (jint) pid};
    jintArray result = (*env)->NewIntArray(env, 2);
    if (result == NULL) {
        close(master);
        kill(-pid, SIGKILL);
        return NULL;
    }
    (*env)->SetIntArrayRegion(env, result, 0, 2, values);
    return result;
}

JNIEXPORT jint JNICALL
Java_com_ainux_terminal_PtyJni_read(JNIEnv *env, jobject thiz, jint fd, jbyteArray buffer,
                                    jint offset, jint length) {
    (void) thiz;
    if (length <= 0) return 0;
    char *tmp = malloc((size_t) length);
    if (tmp == NULL) return -1;

    int result = -1;
    for (;;) {
        struct pollfd pfd;
        pfd.fd = fd;
        pfd.events = POLLIN;
        pfd.revents = 0;
        int ready = poll(&pfd, 1, 100);
        if (ready < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (ready == 0) {
            result = AINUX_READ_TIMEOUT;
            break;
        }
        ssize_t read_count = read(fd, tmp, (size_t) length);
        if (read_count >= 0) {
            result = (int) read_count;
            break;
        }
        if (errno == EINTR || errno == EAGAIN || errno == EWOULDBLOCK) continue;
        break;
    }

    if (result > 0) (*env)->SetByteArrayRegion(env, buffer, offset, result, (jbyte *) tmp);
    free(tmp);
    return result;
}

JNIEXPORT jint JNICALL
Java_com_ainux_terminal_PtyJni_write(JNIEnv *env, jobject thiz, jint fd, jbyteArray buffer,
                                     jint offset, jint length) {
    (void) thiz;
    if (length <= 0) return 0;
    char *tmp = malloc((size_t) length);
    if (tmp == NULL) return -1;
    (*env)->GetByteArrayRegion(env, buffer, offset, length, (jbyte *) tmp);

    int total = 0;
    while (total < length) {
        ssize_t written = write(fd, tmp + total, (size_t) (length - total));
        if (written < 0) {
            if (errno == EINTR) continue;
            if (errno == EAGAIN || errno == EWOULDBLOCK) {
                struct pollfd pfd;
                pfd.fd = fd;
                pfd.events = POLLOUT;
                pfd.revents = 0;
                poll(&pfd, 1, 100);
                continue;
            }
            break;
        }
        total += (int) written;
    }

    free(tmp);
    return total > 0 ? total : -1;
}

JNIEXPORT void JNICALL
Java_com_ainux_terminal_PtyJni_resize(JNIEnv *env, jobject thiz, jint fd, jint rows, jint cols) {
    (void) env;
    (void) thiz;
    struct winsize size;
    memset(&size, 0, sizeof(size));
    size.ws_row = (unsigned short) (rows > 0 ? rows : 24);
    size.ws_col = (unsigned short) (cols > 0 ? cols : 80);
    ioctl(fd, TIOCSWINSZ, &size);
}

JNIEXPORT jint JNICALL
Java_com_ainux_terminal_PtyJni_waitFor(JNIEnv *env, jobject thiz, jint pid) {
    (void) env;
    (void) thiz;
    int status = 0;
    pid_t result;
    do {
        result = waitpid((pid_t) pid, &status, 0);
    } while (result < 0 && errno == EINTR);
    if (result < 0) return -1;
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return 128 + WTERMSIG(status);
    return -1;
}

JNIEXPORT void JNICALL
Java_com_ainux_terminal_PtyJni_signal(JNIEnv *env, jobject thiz, jint pid, jint signal_number) {
    (void) env;
    (void) thiz;
    /* forkpty() makes the child a session and process-group leader, so the negative pid reaches
       proot and every process it spawned inside the rootfs. */
    if (kill(-(pid_t) pid, signal_number) != 0) kill((pid_t) pid, signal_number);
}

JNIEXPORT void JNICALL
Java_com_ainux_terminal_PtyJni_closeFd(JNIEnv *env, jobject thiz, jint fd) {
    (void) env;
    (void) thiz;
    if (fd >= 0) close(fd);
}
