#include <stdint.h>
typedef struct { float x, y, r, col[3], k; } Leak;
typedef struct { const char *name; float sat, con, light, rgb[3], lift[3], ramp[4][3], rampK, glow, edge, split, lines, grain, jit, glitch, pixel, mirror, bulge, poster, ink; Leak leak[2]; } Fx;
typedef struct Look Look;
int fx_count(void); const char *fx_name(int i);
/* amount: 0 to 100. threads: how many cores to use. */
Look *fx_open(int w, int h, int filter, int amount, int threads);
/* Pixels are 0xAARRGGBB. ms is the time in the video, for the filters that move. src and dst can't be the same. */
void fx_run(Look *l, const uint32_t *src, uint32_t *dst, int ms);
void fx_close(Look *l);
