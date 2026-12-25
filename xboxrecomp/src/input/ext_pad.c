/*
 * ext_pad.c -- player 1's pad driven by the host's own touch controls
 * (Android: RacingControlsView.java through android_host.c), merged on top of
 * a real controller like the keyboard and touch_pad.c.
 */
#if (!defined(_WIN32) || defined(XBOXRECOMP_SDL_HOST)) && !defined(__SWITCH__)
#include <math.h>
#include <pthread.h>
#include <stdint.h>
#include <time.h>
#include "ext_pad.h"

static pthread_mutex_t s_lock = PTHREAD_MUTEX_INITIALIZER;
static int s_used, s_digital, s_analog, s_ramp;
static float s_target, s_ly, s_steer;
static uint64_t s_last;
/* A press lasts at least this long: the title reads its pad once a frame, and a
 * quick tap could start and end between two frames. */
#define TAP_NS 90000000ull
static uint64_t s_until[24];             /* 0-15: wButtons bits, 16-23: analog buttons */

static uint64_t now_ns(void)
{
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000000ull + (uint64_t)ts.tv_nsec;
}

void xbox_extpad_set(int digital, int analog, float steer, float ly, int ramp)
{
    pthread_mutex_lock(&s_lock);
    {
        int i, was = (s_digital & 0xFFFF) | s_analog << 16, is = (digital & 0xFFFF) | analog << 16;
        for (i = 0; i < 24; i++)
            if (is & ~was & (1 << i))
                s_until[i] = now_ns() + TAP_NS;
    }
    s_digital = digital; s_analog = analog; s_target = steer; s_ly = ly; s_ramp = ramp;
    s_used = 1;
    pthread_mutex_unlock(&s_lock);
}

int xbox_extpad_active(void) { return s_used; }

static SHORT add(SHORT a, float b)
{
    int v = a + (int)(b * 32767.0f);
    return (SHORT)(v > 32767 ? 32767 : v < -32768 ? -32768 : v);
}

void xbox_extpad_state(XBOX_INPUT_STATE *st)
{
    uint64_t now;
    float dt;
    int i, held;
    if (!s_used)
        return;
    now = now_ns();
    pthread_mutex_lock(&s_lock);
    dt = s_last ? (float)((now - s_last) / 1e9) : 0.0f;
    if (dt > 0.05f) dt = 0.05f;
    s_last = now;
    if (s_ramp) {                       /* arrows: full lock in ~0.16 s, back to the centre faster */
        float rate = (s_target == 0.0f || s_target * s_steer < 0.0f ? 12.0f : 6.0f) * dt;
        float d = s_target - s_steer;
        s_steer += fabsf(d) <= rate ? d : d > 0 ? rate : -rate;
    } else
        s_steer = s_target;
    held = (s_digital & 0xFFFF) | s_analog << 16;
    for (i = 0; i < 24; i++)
        if (now < s_until[i])
            held |= 1 << i;
    st->Gamepad.wButtons |= (WORD)held;
    for (i = 0; i < 8; i++)
        if (held & (0x10000 << i))
            st->Gamepad.bAnalogButtons[i] = 255;
    st->Gamepad.sThumbLX = add(st->Gamepad.sThumbLX, s_steer);
    st->Gamepad.sThumbLY = add(st->Gamepad.sThumbLY, s_ly);
    pthread_mutex_unlock(&s_lock);
}
#endif
