/* backtrace()/backtrace_symbols_fd() for Android: bionic only has execinfo.h
 * from API 33, and this package runs from API 29. */
#ifndef MC3_ANDROID_BACKTRACE_H
#define MC3_ANDROID_BACKTRACE_H
#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>
#include <unistd.h>
#include <unwind.h>

struct mc3_bt { void **out; int n, cap; };

static _Unwind_Reason_Code mc3_bt_frame(struct _Unwind_Context *ctx, void *arg)
{
    struct mc3_bt *bt = arg;
    uintptr_t pc = _Unwind_GetIP(ctx);
    if (pc)
        bt->out[bt->n++] = (void *)pc;
    return bt->n >= bt->cap ? _URC_END_OF_STACK : _URC_NO_REASON;
}

static int backtrace(void **frames, int cap)
{
    struct mc3_bt bt = { frames, 0, cap };
    _Unwind_Backtrace(mc3_bt_frame, &bt);
    return bt.n;
}

static void backtrace_symbols_fd(void *const *frames, int n, int fd)
{
    int i;
    for (i = 0; i < n; i++) {
        Dl_info in = { 0 };
        const char *lib = "?";
        if (dladdr(frames[i], &in) && in.dli_fname) {
            const char *s = in.dli_fname;
            for (lib = s; *s; s++)
                if (*s == '/')
                    lib = s + 1;
        }
        dprintf(fd, "    #%02d %s+0x%lx %s\n", i, lib,
                (unsigned long)((uintptr_t)frames[i] - (uintptr_t)in.dli_fbase),
                in.dli_sname ? in.dli_sname : "");
    }
}
#endif
