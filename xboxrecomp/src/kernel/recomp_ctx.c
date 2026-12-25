/* recomp_ctx.c -- the per-thread register block and who attaches it (recomp_ctx.h). */
#include "recomp_ctx.h"
#ifdef RECOMP_USE_CTX
#include <pthread.h>
#include <stdlib.h>
#include "xbox_memory_layout.h"

/* What a new thread starts with: the resets the __thread definitions had. */
static __thread RecompCtx t_ctx __attribute__((aligned(64))) = {
    .fs_base = XBOX_TIB_MAIN, .fp_control_word = 0x037Fu, .fp_cc = 0x4000,
};

void recomp_ctx_attach(void)
{
    void **tp;
    __asm__("mrs %0, tpidr_el0" : "=r"(tp));
    ((void *volatile *)tp)[2] = &t_ctx;
}

struct start { void *(*fn)(void *); void *arg; };

static void *attached_start(void *p)
{
    struct start s = *(struct start *)p;
    free(p);
    recomp_ctx_attach();
    return s.fn(s.arg);
}

int __real_pthread_create(pthread_t *, const pthread_attr_t *, void *(*)(void *), void *);
int __wrap_pthread_create(pthread_t *t, const pthread_attr_t *a, void *(*fn)(void *), void *arg)
{
    struct start *s = malloc(sizeof *s);
    int r;
    if (!s)
        return 11;                       /* EAGAIN */
    s->fn = fn;
    s->arg = arg;
    r = __real_pthread_create(t, a, attached_start, s);
    if (r)
        free(s);
    return r;
}
#else
void recomp_ctx_attach(void) { }        /* the registers are __thread variables */
#endif
