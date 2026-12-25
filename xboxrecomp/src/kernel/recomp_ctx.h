/*
 * recomp_ctx.h -- the guest register file as one block per thread, reached
 * through a fixed slot next to the thread pointer (Android, AArch64).
 *
 * The registers are __thread everywhere else. A library that an app loads
 * with dlopen gets the dynamic TLS model, though: every g_eax is a call
 * through a TLS descriptor into the dynamic linker. In Midnight Club 3 that
 * was 36% of the game thread on a Snapdragon 665 (simpleperf, 2026-12-24),
 * on top of the registers each call spills. Here it is `mrs; ldr`, which the
 * compiler does once per function: the asm has no inputs and no side
 * effects, so it is common-subexpression material.
 *
 * The slot is bionic's TLS_SLOT_APP (2), kept free for the app.
 *
 * A thread must be attached before it runs anything that names a register:
 * every pthread_create of this library is wrapped (-Wl,--wrap) and does it;
 * threads born elsewhere (SDL's, Java's) call recomp_ctx_attach themselves.
 */
#ifndef RECOMP_CTX_H
#define RECOMP_CTX_H

#if defined(__ANDROID__) && defined(__aarch64__) && !defined(RECOMP_NO_CTX)
#define RECOMP_USE_CTX 1
#include <stdint.h>

#ifndef RECOMP_XMM_DEFINED
#define RECOMP_XMM_DEFINED
typedef union RecompXmm {
    float    f[4];
    double   d[2];
    uint32_t u[4];
    int32_t  i[4];
    uint64_t q[2];
} RecompXmm;
#endif
#ifndef RECOMP_MMX_DEFINED
#define RECOMP_MMX_DEFINED
typedef union RecompMmx {
    int8_t   b[8];
    uint8_t  ub[8];
    int16_t  w[4];
    uint16_t uw[4];
    int32_t  d[2];
    uint32_t ud[2];
    uint64_t q;
} RecompMmx;
#endif

typedef struct RecompCtx {
    uint32_t r_eax, r_ecx, r_edx, r_ebx, r_esp, r_esi, r_edi, ebp;    /* pairs ldp/stp can take */
    uint32_t seh_ebp, fs_base;
    int32_t  fp_top, fp_cmp, df;
    uint16_t fp_control_word, fp_cc;
    unsigned spin_turns;
    double    fp_stack[8];
    RecompXmm xmm[8];
    RecompMmx mm[8];
} RecompCtx;

static inline __attribute__((always_inline)) RecompCtx *recomp_ctx(void)
{
    RecompCtx *c;
    __asm__("mrs %0, tpidr_el0\n\tldr %0, [%0, #16]" : "=r"(c));
    return c;
}
#define RECOMP_CTX (recomp_ctx())

void recomp_ctx_attach(void);

/* The names. In generated code the ones it keeps in C locals (which shadow
 * them) stay free; tools/ctx_regs.py takes care of the few functions that do
 * not. */
#ifndef RECOMP_GENERATED_CODE
#define g_eax (RECOMP_CTX->r_eax)
#define g_ecx (RECOMP_CTX->r_ecx)
#define g_edx (RECOMP_CTX->r_edx)
#define g_ebx (RECOMP_CTX->r_ebx)
#define g_esp (RECOMP_CTX->r_esp)
#define g_esi (RECOMP_CTX->r_esi)
#define g_edi (RECOMP_CTX->r_edi)
#define g_fp_stack (RECOMP_CTX->fp_stack)
#define g_fp_top (RECOMP_CTX->fp_top)
#define g_mm0 (RECOMP_CTX->mm[0])
#define g_mm1 (RECOMP_CTX->mm[1])
#define g_mm2 (RECOMP_CTX->mm[2])
#define g_mm3 (RECOMP_CTX->mm[3])
#define g_mm4 (RECOMP_CTX->mm[4])
#define g_mm5 (RECOMP_CTX->mm[5])
#define g_mm6 (RECOMP_CTX->mm[6])
#define g_mm7 (RECOMP_CTX->mm[7])
#define g_xmm0 (RECOMP_CTX->xmm[0])
#define g_xmm1 (RECOMP_CTX->xmm[1])
#define g_xmm2 (RECOMP_CTX->xmm[2])
#define g_xmm3 (RECOMP_CTX->xmm[3])
#define g_xmm4 (RECOMP_CTX->xmm[4])
#define g_xmm5 (RECOMP_CTX->xmm[5])
#define g_xmm6 (RECOMP_CTX->xmm[6])
#define g_xmm7 (RECOMP_CTX->xmm[7])
#endif
#define g_ebp (RECOMP_CTX->ebp)
#define g_seh_ebp (RECOMP_CTX->seh_ebp)
#define g_fs_base (RECOMP_CTX->fs_base)
#define g_fp_cmp (RECOMP_CTX->fp_cmp)
#define g_fp_cc (RECOMP_CTX->fp_cc)
#define g_fp_control_word (RECOMP_CTX->fp_control_word)
#define g_df (RECOMP_CTX->df)
#endif
#endif
