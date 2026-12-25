/* android_pause.c -- the app leaves the screen and comes back.
 *
 * SDL pauses the thread that pumps its events (host_main.c's service loop)
 * and takes the window's EGL surface away. It expects the GL context on that
 * same thread; ours is current on the renderer's, which went on drawing to
 * a surface that no longer existed: black after coming back, and a race that
 * ran on behind the home screen at 280% CPU (Redmi Note 8, 2026-12-24).
 *
 * So, from SDL's own events: before it goes, the renderer's thread lets go of
 * the context and waits (nv2a_gl_pause_point, wherever it draws or idles),
 * and a thread of ours takes the guest lock, which stops the title and its
 * emulated interrupts. Coming back undoes both; by then SDL has made the new
 * surface. */
#ifdef __ANDROID__
#include <errno.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <time.h>
#include <SDL.h>

extern void xbox_gil_enter(void);
extern void xbox_gil_leave(void);

volatile int xbox_android_paused;
static pthread_mutex_t s_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t s_cv = PTHREAD_COND_INITIALIZER;
static int s_renderer, s_parked;

/* The clock: stopped at s_stop while paused, behind by all the pauses after. */
static volatile int64_t s_behind, s_stop;

static int64_t mono_ns(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000000000ll + ts.tv_nsec;
}

void xbox_android_clock(struct timespec *ts)
{
    int64_t stop = __atomic_load_n(&s_stop, __ATOMIC_ACQUIRE), now;
    now = stop ? stop : mono_ns() - __atomic_load_n(&s_behind, __ATOMIC_ACQUIRE);
    ts->tv_sec = (time_t)(now / 1000000000ll);
    ts->tv_nsec = (long)(now % 1000000000ll);
}

static void *freezer(void *arg)
{
    (void)arg;
    pthread_setname_np(pthread_self(), "MC3 pause");
    for (;;) {
        pthread_mutex_lock(&s_lock);
        while (!xbox_android_paused)
            pthread_cond_wait(&s_cv, &s_lock);
        pthread_mutex_unlock(&s_lock);
        xbox_gil_enter();
        pthread_mutex_lock(&s_lock);
        while (xbox_android_paused)
            pthread_cond_wait(&s_cv, &s_lock);
        pthread_mutex_unlock(&s_lock);
        xbox_gil_leave();
    }
    return NULL;
}

#ifdef MC3_PGO_GEN                          /* the recording build: tools/pgo.sh */
extern void __llvm_profile_set_filename(const char *);
extern int __llvm_profile_write_file(void);
static void pgo_write(void)
{
    static char path[512];
    const char *d = SDL_AndroidGetExternalStoragePath();
    snprintf(path, sizeof path, "%s/mdcr.profraw", d ? d : ".");
    __llvm_profile_set_filename(path);
    fprintf(stderr, "[pgo] %s: %s\n", path, __llvm_profile_write_file() ? "failed" : "written");
}
#endif

/* On the thread that pumps events, as SDL reports them. */
static int SDLCALL on_event(void *u, SDL_Event *e)
{
    (void)u;
    if (e->type == SDL_APP_WILLENTERBACKGROUND) {
        struct timespec ts;
        clock_gettime(CLOCK_REALTIME, &ts);
        ts.tv_nsec += 450 * 1000000L;               /* Java waits half a second for us */
        if (ts.tv_nsec >= 1000000000L) { ts.tv_sec++; ts.tv_nsec -= 1000000000L; }
        pthread_mutex_lock(&s_lock);
        xbox_android_paused = 1;
        pthread_cond_broadcast(&s_cv);
        while (s_renderer && !s_parked)
            if (pthread_cond_timedwait(&s_cv, &s_lock, &ts) == ETIMEDOUT)
                break;
        if (!s_stop)
            __atomic_store_n(&s_stop, mono_ns() - s_behind, __ATOMIC_RELEASE);
        fprintf(stderr, "[app] paused%s\n", s_renderer && !s_parked ? " (the renderer is still busy)" : "");
        pthread_mutex_unlock(&s_lock);
#ifdef MC3_PGO_GEN
        pgo_write();
#endif
    } else if (e->type == SDL_APP_DIDENTERFOREGROUND) {
        pthread_mutex_lock(&s_lock);
        if (xbox_android_paused)
            fprintf(stderr, "[app] resumed\n");
        if (s_stop) {
            __atomic_store_n(&s_behind, mono_ns() - s_stop, __ATOMIC_RELEASE);
            __atomic_store_n(&s_stop, 0, __ATOMIC_RELEASE);
        }
        xbox_android_paused = 0;
        pthread_cond_broadcast(&s_cv);
        pthread_mutex_unlock(&s_lock);
    }
    return 1;
}

void xbox_android_pause_install(void)
{
    pthread_t th;
    SDL_AddEventWatch(on_event, NULL);
    if (pthread_create(&th, NULL, freezer, NULL) == 0)
        pthread_detach(th);
}

/* The renderer's thread, its context current: waits out a pause. */
void xbox_android_pause_wait(SDL_Window *win, SDL_GLContext ctx)
{
    SDL_GL_MakeCurrent(win, NULL);
    pthread_mutex_lock(&s_lock);
    s_parked = 1;
    pthread_cond_broadcast(&s_cv);
    while (xbox_android_paused)
        pthread_cond_wait(&s_cv, &s_lock);
    s_parked = 0;
    pthread_mutex_unlock(&s_lock);
    while (SDL_GL_MakeCurrent(win, ctx) != 0) {     /* the surface may be a moment late */
        static int n;
        if (n++ < 5)
            fprintf(stderr, "[app] context after the pause: %s\n", SDL_GetError());
        SDL_Delay(50);
        if (xbox_android_paused) {
            xbox_android_pause_wait(win, ctx);
            return;
        }
    }
    SDL_GL_SetSwapInterval(0);
}

void xbox_android_pause_renderer(void)
{
    pthread_mutex_lock(&s_lock);
    s_renderer = 1;
    pthread_mutex_unlock(&s_lock);
}
#endif
