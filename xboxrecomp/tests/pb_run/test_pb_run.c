/* nv2a_pb_exec_run against nv2a_pb_exec_method: random commands both ways, the
 * same state after each. Linux, from the toolkit's root:
 *   gcc -O1 -w -Isrc/kernel -Isrc tests/pb_run/test_pb_run.c \
 *       -Wl,--unresolved-symbols=ignore-all -no-pie -lm -o /tmp/pb_run && /tmp/pb_run
 * (nothing it calls reaches the rest of the kernel, hence the unresolved symbols) */
#include "../../src/kernel/nv2a_pb_exec.c"

static uint32_t rnd(void) { static uint32_t s = 1; s ^= s << 13; s ^= s >> 17; return s ^= s << 5; }

int main(void)
{
    static __typeof__(s_gpu) g0, g1;
    static __typeof__(s_vp) v0, v1;
    static uint32_t r0[sizeof s_reg / 4], r1[sizeof s_reg / 4], p[2048];
    unsigned n, taken = 0, i;
    s_fs.on = 0;
    nv2a_pb_exec_method(0, 0x0304, 0);              /* first-call set-up */
    for (n = 0; n < 20000; n++) {
        int kind = rnd() % 4, noninc = kind < 2, took;
        uint32_t count = 1 + rnd() % (kind < 2 ? 2047 : 32);
        uint32_t m = kind == 0 ? 0x1800 : kind == 1 ? 0x1818 : 0x0B80;
        if (kind >= 2) m += 4 * (rnd() % (33 - count));
        for (i = 0; i < count; i++) p[i] = rnd() % 5 ? rnd() : 7;
        s_gpu.prim = rnd() % 8 ? 5 : 0;
        if (rnd() % 3 == 0) s_gpu.idx_count = rnd() % 4 ? 0 : 65536 - rnd() % 3000;
        if (rnd() % 3 == 0) s_gpu.inline_count = rnd() % 4 ? 0 : 65536 - rnd() % 3000;
        if (rnd() % 3 == 0) s_vp.const_load = rnd() % 200;
        g0 = s_gpu; v0 = s_vp; memcpy(r0, s_reg, sizeof r0);
        for (i = 0; i < count; i++) nv2a_pb_exec_method(0, noninc ? m : m + 4 * i, p[i]);
        g1 = s_gpu; v1 = s_vp; memcpy(r1, s_reg, sizeof r1);
        s_gpu = g0; s_vp = v0; memcpy(s_reg, r0, sizeof r0);
        memset(s_reg_dirty, 0, sizeof s_reg_dirty);
        took = nv2a_pb_exec_run(m, noninc, p, count);
        taken += took;
        if (!took || memcmp(&s_gpu, &g1, sizeof g1) || memcmp(&s_vp, &v1, sizeof v1) || memcmp(s_reg, r1, sizeof r1)) {
            printf("FAIL #%u method %04X count %u took %d: gpu %d vp %d reg %d\n", n, m, count, took,
                   memcmp(&s_gpu, &g1, sizeof g1), memcmp(&s_vp, &v1, sizeof v1), memcmp(s_reg, r1, sizeof r1));
            return 1;
        }
        for (i = 0; i < sizeof r1 / 4; i++)
            if (r1[i] != r0[i] && !s_reg_dirty[i >> 4]) { printf("FAIL #%u: register %X not marked\n", n, i * 4); return 1; }
    }
    printf("ok: %u commands, %u taken whole\n", n, taken);
    return 0;
}
