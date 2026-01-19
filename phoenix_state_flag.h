/* PHOENIX: Global flag to track if state was explicitly provided via Intent */
/* This flag is set by platform_unix.c when EXTRA_SAVESTATE Intent is parsed */
/* and checked by retroarch.c to distinguish Intent states from auto-discovered states */

#ifndef PHOENIX_STATE_FLAG_H
#define PHOENIX_STATE_FLAG_H

#include <stdbool.h>

extern bool phoenix_explicit_state_requested;

#endif /* PHOENIX_STATE_FLAG_H */
