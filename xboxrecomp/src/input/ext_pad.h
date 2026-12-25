/* ext_pad.h -- a pad driven by the host's own touch controls (ext_pad.c). */
#ifndef XBOX_EXT_PAD_H
#define XBOX_EXT_PAD_H
#include "xinput_xbox.h"
/* digital: XBOX_GAMEPAD_* bits; analog: bit i = analog button i held; steer, ly: -1..1 (up is +);
 * ramp: the stick eases towards steer instead of jumping. */
void xbox_extpad_set(int digital, int analog, float steer, float ly, int ramp);
int  xbox_extpad_active(void);
void xbox_extpad_state(XBOX_INPUT_STATE *st);
#endif
