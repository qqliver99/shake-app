// The filters on the processor, in whole numbers: phones from 2009 can't do fractions quickly. The same steps, in the same order, as the shader in public/filters.js.
#include "fx.h"
#include <math.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>
#include "table.h"
#define LOW 768  /* colours can go past both ends before the curve brings them back */
#define DIST 1024
struct Look {
  const Fx *f; int w, h, k, threads, u16, glow, edge; int m[9]; uint8_t curve[3][LOW + 1792], poster[256]; uint8_t ramp[256][3]; int rampK, half; uint8_t *line; int grain, cell; int ink, inkAt;
  int *cols; int split, jit, glitch, band, strip, pixel; int *bulge; int64_t bulgeR2;
  int lw, lh, lstep; uint8_t *soft, *soft2; uint8_t glowT[256]; uint8_t edgeT[DIST + 1]; int64_t edgeR2; uint8_t leakT[2][DIST + 1]; int64_t leakR2[2]; int lx[2], ly[2];
};
typedef struct { Look *l; const uint32_t *s; uint32_t *d; int ms, from, to; } Job;
int fx_count(void) { return sizeof FILTERS / sizeof *FILTERS; }
const char *fx_name(int i) { return FILTERS[i].name; }
static inline int top(int v, int most) { return v < 0 ? 0 : v > most ? most : v; }
static inline uint32_t noise(uint32_t x, uint32_t y, uint32_t t) { uint32_t h = x * 374761393u + y * 668265263u + t * 2147483647u + 1274126177u; h = (h ^ (h >> 13)) * 1274126177u; return (h ^ (h >> 16)) >> 8; }
static int byte(float v) { return top((int) (v * 255 + .5f), 255); }

Look *fx_open(int w, int h, int n, int amount, int threads) {
  if (w < 2 || h < 2) return 0; Look *l = calloc(1, sizeof *l); if (!l) return 0; if (n < 0 || n >= fx_count()) n = 0; const Fx *f = l->f = FILTERS + n; l->w = w; l->h = h; l->k = n ? top(amount, 100) * 256 / 100 : 0; l->threads = threads < 1 ? 1 : threads > 8 ? 8 : threads; if (!l->k) return l;
  float u = (w < h ? w : h) / 100.f, k = l->k / 256.f, lum[3] = {.299f, .587f, .114f}; int i, j, x, y;
  for (i = 0; i < 3; i++) for (j = 0; j < 3; j++) l->m[i * 3 + j] = (int) floorf((lum[j] * (1 - f->sat) + (i == j ? f->sat : 0)) * f->rgb[i] * 1024 + .5f);
  for (i = 0; i < 3; i++) for (j = 0; j < LOW + 1792; j++) { float c = ((j - LOW) / 255.f - .5f) * f->con + .5f; c *= fabsf(f->light); c = c < 0 ? 0 : c > 1 ? 1 : c; l->curve[i][j] = byte(f->lift[i] + c * (1 - f->lift[i])); }
  for (j = 0; j < 256; j++) { float a = j / 255.f * 3; int p = a < 1 ? 0 : a < 2 ? 1 : 2; for (i = 0; i < 3; i++) l->ramp[j][i] = byte(f->ramp[p][i] + (f->ramp[p + 1][i] - f->ramp[p][i]) * (a - p)); l->poster[j] = f->poster > 0 ? byte(floorf(j / 255.f * f->poster + .5f) / f->poster) : j; float g = j / 255.f; l->glowT[j] = byte(g * g * f->glow); }
  l->rampK = (int) (f->rampK * 256); l->grain = (int) (f->grain * 256); l->cell = (int) (.35f * u); if (l->cell < 1) l->cell = 1; l->split = (int) (f->split * u * k + .5f); l->jit = (int) (f->jit * u * k * 256); l->glitch = (int) (f->glitch * 2 * u * k * 256); l->band = (int) (1.5f * u) > 0 ? (int) (1.5f * u) : 1; l->strip = (int) (5 * u) > 0 ? (int) (5 * u) : 1;
  l->pixel = f->pixel > 0 ? (int) (f->pixel * u + .5f) : 0; if (f->pixel > 0 && l->pixel < 2) l->pixel = 2; l->ink = (int) (f->ink * 3.2f * 256); l->inkAt = (int) (.45f * u + .5f); if (l->inkAt < 1) l->inkAt = 1;
  l->line = malloc(h); l->cols = malloc(w * sizeof(int)); if (!l->line || !l->cols) { fx_close(l); return 0; } for (y = 0; y < h; y++) l->line[y] = byte(1 - f->lines * (.5f + .5f * sinf((y + .5f) / u * 4.2f)));
  for (x = 0; x < w; x++) { int p = x; if (f->mirror > 0 && p > w - 1 - p) p = w - 1 - p; l->cols[x] = p; }
  float half = sqrtf((float) w * w + (float) h * h) / 2; l->edge = f->edge != 0 ? f->edge > 0 ? 1 : -1 : 0; l->edgeR2 = (int64_t) (half * half) + 1; for (j = 0; j <= DIST; j++) { float d = (sqrtf(j / (float) DIST) - .3f) / .7f; d = d < 0 ? 0 : d > 1 ? 1 : d; l->edgeT[j] = byte(fabsf(f->edge) * d * d); }
  for (i = 0; i < 2; i++) { const Leak *q = f->leak + i; float r = q->r * 100 * u; l->lx[i] = (int) (q->x * w); l->ly[i] = (int) (q->y * h); l->leakR2[i] = q->k > 0 ? (int64_t) (r * r) + 1 : 0; for (j = 0; j <= DIST; j++) { float d = 1 - sqrtf(j / (float) DIST); l->leakT[i][j] = byte(d * d * q->k); } }
  if (f->bulge > 0) { float r = 50 * u; l->bulgeR2 = (int64_t) (r * r) + 1; if (!(l->bulge = malloc((DIST + 1) * sizeof(int)))) { fx_close(l); return 0; } for (j = 0; j <= DIST; j++) { float d = sqrtf(j / (float) DIST), b = f->bulge * k; l->bulge[j] = (int) ((1 - b + d * b) * 65536); } }
  if (f->glow > 0) { l->lstep = (int) (u * 2.8f); if (l->lstep < 1) l->lstep = 1; l->lw = (w + l->lstep - 1) / l->lstep; l->lh = (h + l->lstep - 1) / l->lstep; l->soft = malloc(l->lw * l->lh * 3); l->soft2 = malloc(l->lw * l->lh * 3); if (!l->soft || !l->soft2) { fx_close(l); return 0; } }
  return l;
}
void fx_close(Look *l) { if (!l) return; free(l->line); free(l->cols); free(l->bulge); free(l->soft); free(l->soft2); free(l); }

static void soften(Look *l, const uint32_t *s) {
  int w = l->w, h = l->h, n = l->lstep, skip = n > 8 ? n / 4 : 1, go, x, y, i;
  for (y = 0; y < l->lh; y++) for (x = 0; x < l->lw; x++) { uint32_t r = 0, g = 0, b = 0, c = 0; int a, d, y1 = (y + 1) * n < h ? (y + 1) * n : h, x1 = (x + 1) * n < w ? (x + 1) * n : w; for (a = y * n; a < y1; a += skip) for (d = x * n; d < x1; d += skip) { uint32_t p = s[a * w + d]; r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255; c++; } uint8_t *o = l->soft + (y * l->lw + x) * 3; o[0] = r / c; o[1] = g / c; o[2] = b / c; }
  for (go = 0; go < 2; go++) { for (y = 0; y < l->lh; y++) for (x = 0; x < l->lw; x++) for (i = 0; i < 3; i++) { int sum = 0, a, d; for (a = -1; a < 2; a++) for (d = -1; d < 2; d++) sum += l->soft[(top(y + a, l->lh - 1) * l->lw + top(x + d, l->lw - 1)) * 3 + i]; l->soft2[(y * l->lw + x) * 3 + i] = (sum * 455) >> 12; } uint8_t *t = l->soft; l->soft = l->soft2; l->soft2 = t; }
}
#define LUM(p) ((((p) >> 16 & 255) * 77 + ((p) >> 8 & 255) * 150 + ((p) & 255) * 29) >> 8)
static inline int scr(int a, int b) { return a + b - ((a * b * 257 + 32768) >> 16); }
static inline int part(int a, int k) { return (a * k * 257 + 32768) >> 16; } /* a*k/255 */
static void rows(Job *j) {
  Look *l = j->l; const Fx *f = l->f; int w = l->w, h = l->h, x, y, i, k = l->k, T = j->ms * 12 / 1000, G = j->ms * 6 / 1000, flip = f->light < 0; const int *m = l->m;
  for (y = j->from; y < j->to; y++) {
    uint32_t *d = j->d + y * w; int sy = y, shift = 0; if (l->pixel) sy = top(y / l->pixel * l->pixel + l->pixel / 2, h - 1);
    if (l->jit) { uint32_t b = y / l->band; shift += ((int) (noise(b, 7, T) & 255) - 128) * l->jit / 65536 * ((noise(b, 3, T) & 255) > 237 ? 9 : 1); }
    if (l->glitch) { uint32_t b = y / l->strip; if ((noise(b, 1, G) & 255) > 179) shift += ((int) (noise(b, 2, G) & 255) - 128) * (l->glitch / 256) / 256; }
    int64_t dy = 2 * y + 1 - h; const uint8_t *s0 = 0, *s1 = 0; int fy = 0; if (l->soft) { int a = (2 * y + 1) * 128 / l->lstep - 128, b; if (a < 0) a = 0; b = a >> 8; fy = a & 255; if (b > l->lh - 1) b = l->lh - 1; s0 = l->soft + b * l->lw * 3; s1 = b + 1 < l->lh ? s0 + l->lw * 3 : s0; }
    for (x = 0; x < w; x++) {
      int px = l->cols[x], py = sy; int64_t dx = 2 * x + 1 - w;
      if (l->pixel) px = top(px / l->pixel * l->pixel + l->pixel / 2, w - 1);
      if (l->bulge) { int64_t q = (dx * dx + dy * dy) / 4; if (q < l->bulgeR2) { int z = l->bulge[q * DIST / l->bulgeR2]; px = top((int) ((dx * z / 65536 + w) / 2), w - 1); py = top((int) ((dy * z / 65536 + h) / 2), h - 1); } }
      if (shift) px = top(px + shift, w - 1);
      const uint32_t *row = j->s + py * w; uint32_t was = row[px]; int c[3] = {was >> 16 & 255, was >> 8 & 255, was & 255}, o0 = c[0], o1 = c[1], o2 = c[2];
      if (l->split) { c[0] = row[top(px - l->split, w - 1)] >> 16 & 255; c[2] = row[top(px + l->split, w - 1)] & 255; }
      if (s0) { int a = (2 * px + 1) * 128 / l->lstep - 128, b, z; if (a < 0) a = 0; b = a >> 8; z = a & 255; if (b > l->lw - 1) b = l->lw - 1; int n = b + 1 < l->lw ? b + 1 : b; for (i = 0; i < 3; i++) { int v0 = s0[b * 3 + i] * (256 - z) + s0[n * 3 + i] * z, v1 = s1[b * 3 + i] * (256 - z) + s1[n * 3 + i] * z; c[i] = scr(c[i], l->glowT[(v0 * (256 - fy) + v1 * fy) >> 16]); } }
      int line = 255; if (l->ink) { int e = l->inkAt; const uint32_t *a = j->s + top(py - e, h - 1) * w, *b = j->s + top(py + e, h - 1) * w; int x0 = top(px - e, w - 1), x1 = top(px + e, w - 1), p = LUM(a[x0]) - LUM(b[x1]), q = LUM(a[x1]) - LUM(b[x0]); line = 255 - top((((p < 0 ? -p : p) + (q < 0 ? -q : q)) * l->ink >> 8) - 64, 255); }
      if (flip) { c[0] = 255 - c[0]; c[1] = 255 - c[1]; c[2] = 255 - c[2]; }
      int r = (c[0] * m[0] + c[1] * m[1] + c[2] * m[2]) >> 10, g = (c[0] * m[3] + c[1] * m[4] + c[2] * m[5]) >> 10, b = (c[0] * m[6] + c[1] * m[7] + c[2] * m[8]) >> 10;
      r = l->curve[0][top(r + LOW, LOW + 1791)]; g = l->curve[1][top(g + LOW, LOW + 1791)]; b = l->curve[2][top(b + LOW, LOW + 1791)];
      if (l->rampK) { const uint8_t *q = l->ramp[(r * 77 + g * 150 + b * 29) >> 8]; r += ((q[0] - r) * l->rampK) >> 8; g += ((q[1] - g) * l->rampK) >> 8; b += ((q[2] - b) * l->rampK) >> 8; }
      if (f->poster > 0) { r = l->poster[r]; g = l->poster[g]; b = l->poster[b]; }
      if (line < 255) { r = part(r, line); g = part(g, line); b = part(b, line); }
      for (i = 0; i < 2; i++) if (l->leakR2[i]) { int64_t ax = x - l->lx[i], ay = y - l->ly[i], q = ax * ax + ay * ay; if (q < l->leakR2[i]) { int z = l->leakT[i][q * DIST / l->leakR2[i]]; const float *col = f->leak[i].col; if (z) { r = scr(r, z * (int) (col[0] * 256) >> 8); g = scr(g, z * (int) (col[1] * 256) >> 8); b = scr(b, z * (int) (col[2] * 256) >> 8); } } }
      if (l->edge) { int z = l->edgeT[top((int) ((dx * dx + dy * dy) / 4 * DIST / l->edgeR2), DIST)]; if (l->edge > 0) { r -= part(r, z); g -= part(g, z); b -= part(b, z); } else { r += part(255 - r, z); g += part(255 - g, z); b += part(255 - b, z); } }
      if (f->lines > 0) { int z = l->line[y]; r = part(r, z); g = part(g, z); b = part(b, z); }
      if (l->grain) { int z = (((int) (noise(x / l->cell, y / l->cell, T + 9) & 255) - 128) * l->grain) >> 8; r = top(r + z, 255); g = top(g + z, 255); b = top(b + z, 255); }
      if (k < 256) { r = o0 + ((r - o0) * k >> 8); g = o1 + ((g - o1) * k >> 8); b = o2 + ((b - o2) * k >> 8); }
      d[x] = 0xff000000u | r << 16 | g << 8 | b;
    }
  }
}
static void *work(void *j) { rows(j); return 0; }
void fx_run(Look *l, const uint32_t *s, uint32_t *d, int ms) {
  if (!l->k) { memcpy(d, s, (size_t) l->w * l->h * 4); return; } if (l->soft) soften(l, s);
  Job j[8]; pthread_t t[8]; int n = l->threads, i, on[8] = {0}; for (i = 0; i < n; i++) { Job q = {l, s, d, ms, l->h * i / n, l->h * (i + 1) / n}; j[i] = q; if (i) on[i] = !pthread_create(&t[i], 0, work, &j[i]); } rows(&j[0]); for (i = 1; i < n; i++) if (on[i]) pthread_join(t[i], 0); else rows(&j[i]);
}
