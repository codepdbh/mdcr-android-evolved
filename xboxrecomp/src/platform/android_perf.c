/*
 * android_perf.c -- where the title's threads run on a phone.
 *
 * Guest threads take turns under the guest lock, so each looks lightly loaded
 * to the scheduler even when together they fill a core, and some kernels
 * (MediaTek's above all) then leave them on the little cores. The policy is
 * NFSU2 Recompiled for Android's (host_performance.h), from player reports:
 *
 *   4 or more fast cores   every thread of ours stays on them
 *   fewer (2+6: Helio G85/G99)   only the two heaviest: the title's own
 *                          thread and the OpenGL one; the rest where Android
 *                          puts them
 *   all alike              nothing to choose
 *
 * "Fast" is 60% of the fastest core's capacity. And ADPF (Android 13+): the
 * three heavy threads report each frame's work against its target, so the
 * governor raises the clock before a frame is late instead of after.
 * MDCR_AFFINITY=0 and MDCR_ADPF=0 switch them off.
 */
#ifdef __ANDROID__
#define _GNU_SOURCE
#include <dlfcn.h>
#include <pthread.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>

enum { NONE, HEAVY, ALL };
static cpu_set_t s_fast;
static int s_policy;
static pthread_once_t s_once = PTHREAD_ONCE_INIT;

static long cpu_value(int cpu, const char *file)
{
    char path[96];
    long v = -1;
    FILE *f;
    snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/%s", cpu, file);
    if ((f = fopen(path, "r")) != NULL) {
        if (fscanf(f, "%ld", &v) != 1)
            v = -1;
        fclose(f);
    }
    return v;
}

static void choose(void)
{
    const char *file = "cpu_capacity", *e = getenv("MDCR_AFFINITY");
    long speed[32], best = 0;
    int cpu, online = 0, fast = 0;
    if (cpu_value(0, file) <= 0)
        file = "cpufreq/cpuinfo_max_freq";
    fprintf(stderr, "[cpu] %s:", file);
    for (cpu = 0; cpu < 32; cpu++) {
        speed[cpu] = cpu_value(cpu, file);
        if (speed[cpu] <= 0)
            continue;
        online++;
        if (speed[cpu] > best)
            best = speed[cpu];
        fprintf(stderr, " %ld", speed[cpu]);
    }
    CPU_ZERO(&s_fast);
    for (cpu = 0; cpu < 32; cpu++)
        if (speed[cpu] > 0 && speed[cpu] * 10 >= best * 6) {
            CPU_SET(cpu, &s_fast);
            fast++;
        }
    s_policy = !fast || fast >= online || (e && *e == '0') ? NONE : fast >= 4 ? ALL : HEAVY;
    fprintf(stderr, "; %d fast; %s\n", fast, s_policy == ALL ? "every thread on them"
            : s_policy == HEAVY ? "the title's and OpenGL's threads on them" : "left to Android");
}

/* Every thread the runtime makes (win32_compat.c). */
void xbox_nx_spread_thread(void)
{
    pthread_once(&s_once, choose);
    if (s_policy == ALL)
        sched_setaffinity(0, sizeof s_fast, &s_fast);
}
void xbox_nx_track_thread(void *entry) { (void)entry; }

/* ── ADPF ── */
static int32_t s_tid[8];
static int s_ntid;

/* The threads a frame is made of; fixed_core: worth a fast core of its own. */
void xbox_android_frame_thread(const char *name, int fixed_core)
{
    int i = __atomic_fetch_add(&s_ntid, 1, __ATOMIC_SEQ_CST);
    pthread_setname_np(pthread_self(), name);
    if (i < 8)
        __atomic_store_n(&s_tid[i], gettid(), __ATOMIC_SEQ_CST);
    pthread_once(&s_once, choose);
    if (s_policy == ALL || (s_policy == HEAVY && fixed_core))
        if (sched_setaffinity(0, sizeof s_fast, &s_fast) != 0)
            fprintf(stderr, "[cpu] %s: affinity refused\n", name);
}

void xbox_android_frame_done(int64_t work_ns, int64_t target_ns)
{
    static int (*report)(void *, int64_t);
    static int (*update)(void *, int64_t);
    static void *session;
    static int64_t target;
    static int frames;
    if (frames < 60 && ++frames == 60) {           /* by now every thread exists */
        const char *e = getenv("MDCR_ADPF");
        void *lib = e && *e == '0' ? NULL : dlopen("libandroid.so", RTLD_NOW);
        void *(*manager)(void) = lib ? (void *(*)(void))dlsym(lib, "APerformanceHint_getManager") : NULL;
        void *(*create)(void *, const int32_t *, size_t, int64_t) = lib
            ? (void *(*)(void *, const int32_t *, size_t, int64_t))dlsym(lib, "APerformanceHint_createSession") : NULL;
        void *m = manager ? manager() : NULL;
        int n = __atomic_load_n(&s_ntid, __ATOMIC_SEQ_CST);
        report = lib ? (int (*)(void *, int64_t))dlsym(lib, "APerformanceHint_reportActualWorkDuration") : NULL;
        update = lib ? (int (*)(void *, int64_t))dlsym(lib, "APerformanceHint_updateTargetWorkDuration") : NULL;
        if (m && create && report && n > 0)
            session = create(m, s_tid, (size_t)(n > 8 ? 8 : n), target = target_ns);
        fprintf(stderr, "[cpu] ADPF frame hints: %s (%d threads)\n", session ? "on" : "not available", n);
    }
    if (!session || work_ns <= 0)
        return;
    if (target != target_ns && update)
        update(session, target = target_ns);
    report(session, work_ns);
}
#endif
