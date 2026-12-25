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
static int s_tap_d, s_tap_a;            /* pressed since the last read: a tap between two reads still counts */

void xbox_extpad_set(int digital, int analog, float steer, float ly, int ramp)
{
    pthread_mutex_lock(&s_lock);
    s_tap_d |= digital & ~s_digital;
    s_tap_a |= analog & ~s_analog;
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
    struct timespec ts;
    uint64_t now;
    float dt;
    int i, an;
    if (!s_used)
        return;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    now = (uint64_t)ts.tv_sec * 1000000000ull + (uint64_t)ts.tv_nsec;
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
    st->Gamepad.wButtons |= (WORD)(s_digital | s_tap_d);
    an = s_analog | s_tap_a;
    s_tap_d = s_tap_a = 0;
    for (i = 0; i < 8; i++)
        if (an & (1 << i))
            st->Gamepad.bAnalogButtons[i] = 255;
    st->Gamepad.sThumbLX = add(st->Gamepad.sThumbLX, s_steer);
    st->Gamepad.sThumbLY = add(st->Gamepad.sThumbLY, s_ly);
    pthread_mutex_unlock(&s_lock);
}
#endif
