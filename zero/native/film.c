// Plays a video through, puts a filter and a picture (text, drawings, the watermark) on every frame, and writes it as a new one: H.264 and AAC in MP4, which every phone, SHAKE!! and the Mac can play.
// FFmpeg opens and closes the files, openh264 makes the picture. Nothing here needs more than Android 2.0.
#ifndef TEST
#include <jni.h>
#endif
#include <string.h>
#include <stdlib.h>
#include <unistd.h>
#include "libavcodec/avcodec.h"
#include "libavformat/avformat.h"
#include "libavutil/display.h"
#include "libavutil/imgutils.h"
#include "libavutil/opt.h"
#include "libswresample/swresample.h"
#include "libswscale/swscale.h"
#include "codec_api.h"
#include "fx.h"

#ifdef __ANDROID__
/* Android 2's own one of these has a single lock for everybody, so a first time inside another first time waits for itself forever. FFmpeg does that. This one goes before it. */
#include <pthread.h>
int pthread_once(pthread_once_t *o, void (*go)(void)) { volatile int *s = (volatile int *) o; __sync_synchronize(); if (*s == 2) return 0; if (__sync_bool_compare_and_swap(s, 0, 1)) { go(); __sync_synchronize(); *s = 2; return 0; } while (*s != 2) usleep(500); __sync_synchronize(); return 0; }
#endif

static volatile int done, halt; // thousandths; set to stop
static int stopped(void *x) { return halt; }

typedef struct { AVFormatContext *in; AVCodecContext *dec; int vs, as, W, H, turn, sw, sh; int64_t start, length; struct SwsContext *sws; uint32_t *flat; int from; int fw, fh; enum AVPixelFormat ff; } Video;
static void shut(Video *v) { avcodec_free_context(&v->dec); avformat_close_input(&v->in); sws_freeContext(v->sws); av_freep(&v->flat); }
static int cores(void) { long n = sysconf(_SC_NPROCESSORS_ONLN); return n < 1 ? 1 : n > 4 ? 4 : (int) n; }
static AVCodecContext *decoder(AVStream *s, int threads) { AVCodec *c = avcodec_find_decoder(s->codecpar->codec_id); AVCodecContext *x = c ? avcodec_alloc_context3(c) : 0; if (!x) return 0; if (avcodec_parameters_to_context(x, s->codecpar) < 0) { avcodec_free_context(&x); return 0; } x->thread_count = threads; x->pkt_timebase = s->time_base; if (avcodec_open2(x, c, 0) < 0) avcodec_free_context(&x); return x; }
/* most: the longest side of what comes out. */
static int open_video(Video *v, const char *path, int most) {
  memset(v, 0, sizeof *v); if (!(v->in = avformat_alloc_context())) return -1; v->in->interrupt_callback.callback = stopped;
  if (avformat_open_input(&v->in, path, 0, 0) < 0 || avformat_find_stream_info(v->in, 0) < 0) return -1;
  v->vs = av_find_best_stream(v->in, AVMEDIA_TYPE_VIDEO, -1, -1, 0, 0); if (v->vs < 0) return -1; v->as = av_find_best_stream(v->in, AVMEDIA_TYPE_AUDIO, -1, v->vs, 0, 0);
  AVStream *s = v->in->streams[v->vs]; if (!(v->dec = decoder(s, cores()))) return -2;
  int w = s->codecpar->width, h = s->codecpar->height; if (w < 16 || h < 16 || w > 8192 || h > 8192) return -2; AVRational a = s->sample_aspect_ratio.num > 0 ? s->sample_aspect_ratio : s->codecpar->sample_aspect_ratio; double dw = w, dh = h; if (a.num > 0 && a.den > 0) dw = dw * a.num / a.den;
  uint8_t *m = av_stream_get_side_data(s, AV_PKT_DATA_DISPLAYMATRIX, 0); if (m) { double t = -av_display_rotation_get((int32_t *) m); if (t == t) v->turn = (((int) (t / 90 + (t < 0 ? -.5 : .5)) % 4) + 4) % 4; }
  double k = most / (dw > dh ? dw : dh); if (k > 1) k = 1; v->sw = (int) (dw * k / 16 + .5) * 16; v->sh = (int) (dh * k / 16 + .5) * 16; /* old players scramble anything that isn't in sixteens */ if (v->sw < 16) v->sw = 16; if (v->sh < 16) v->sh = 16; v->W = v->turn & 1 ? v->sh : v->sw; v->H = v->turn & 1 ? v->sw : v->sh;
  v->start = v->in->start_time == AV_NOPTS_VALUE ? 0 : v->in->start_time; v->length = v->in->duration > 0 ? v->in->duration : 0; return 0;
}
/* One frame as pixels, the right way up, W by H. */
static int pixels(Video *v, AVFrame *f, uint32_t *to) {
  if (!v->sws || v->fw != f->width || v->fh != f->height || v->ff != f->format) {
    sws_freeContext(v->sws); v->fw = f->width; v->fh = f->height; v->ff = f->format; v->sws = sws_getContext(f->width, f->height, f->format, v->sw, v->sh, AV_PIX_FMT_RGB32, SWS_FAST_BILINEAR, 0, 0, 0); if (!v->sws) return -1;
    int full = f->color_range == AVCOL_RANGE_JPEG; sws_setColorspaceDetails(v->sws, sws_getCoefficients(f->colorspace == AVCOL_SPC_BT709 ? SWS_CS_ITU709 : SWS_CS_DEFAULT), full, sws_getCoefficients(SWS_CS_DEFAULT), 1, 0, 1 << 16, 1 << 16);
  }
  if (v->turn && !v->flat && !(v->flat = av_malloc((size_t) v->sw * v->sh * 4 + 64))) return -1; uint8_t *d[4] = {(uint8_t *) (v->turn ? v->flat : to)}; int n[4] = {v->sw * 4}; sws_scale(v->sws, (const uint8_t *const *) f->data, f->linesize, 0, f->height, d, n);
  int x, y, w = v->sw, h = v->sh; if (v->turn) for (y = 0; y < h; y++) { const uint32_t *s = v->flat + y * w; for (x = 0; x < w; x++) if (v->turn == 1) to[x * h + h - 1 - y] = s[x]; else if (v->turn == 2) to[(h - 1 - y) * w + w - 1 - x] = s[x]; else to[(w - 1 - x) * h + y] = s[x]; }
  return 0;
}
static void put(uint32_t *d, const uint32_t *o, int n) { int i; for (i = 0; i < n; i++) { uint32_t a = o[i] >> 24, p; if (!a) continue; if (a == 255) { d[i] = o[i]; continue; } a += a >> 7; p = d[i]; uint32_t rb = ((o[i] & 0xff00ff) * a + (p & 0xff00ff) * (256 - a)) >> 8, g = ((o[i] & 0xff00) * a + (p & 0xff00) * (256 - a)) >> 8; d[i] = 0xff000000u | (rb & 0xff00ff) | (g & 0xff00); } }

typedef struct { AVCodecContext *dec, *enc; SwrContext *swr; AVStream *out; AVFrame *f; int have; int64_t next; int copy, began; } Sound;
static int drain(AVFormatContext *o, AVCodecContext *e, AVStream *s) { AVPacket p; av_init_packet(&p); p.data = 0; p.size = 0; int r; while ((r = avcodec_receive_packet(e, &p)) >= 0) { av_packet_rescale_ts(&p, e->time_base, s->time_base); p.stream_index = s->index; if ((r = av_interleaved_write_frame(o, &p)) < 0) return r; } return r == AVERROR(EAGAIN) || r == AVERROR_EOF ? 0 : r; }
static int sound_out(AVFormatContext *o, Sound *a, AVFrame *in, int last) { // pieces of 1024, which is what AAC wants
  const uint8_t **d = in ? (const uint8_t **) in->extended_data : 0; int n = in ? in->nb_samples : 0;
  for (;;) {
    uint8_t *to[8]; int i, c = a->enc->channels; for (i = 0; i < c; i++) to[i] = a->f->data[i] + a->have * 4; int got = swr_convert(a->swr, to, a->enc->frame_size - a->have, d, n); if (got < 0) return got; d = 0; n = 0; a->have += got;
    if (a->have < a->enc->frame_size) { if (!last || !a->have) break; for (i = 0; i < c; i++) memset(a->f->data[i] + a->have * 4, 0, (a->enc->frame_size - a->have) * 4); last = 0; }
    a->f->pts = a->next; a->next += a->enc->frame_size; a->f->nb_samples = a->enc->frame_size; if (avcodec_send_frame(a->enc, a->f) < 0 || drain(o, a->enc, a->out) < 0) return -1; a->have = 0; if (av_frame_make_writable(a->f) < 0) return -1;
  }
  return 0;
}
static void sound_shut(Sound *a) { avcodec_free_context(&a->dec); avcodec_free_context(&a->enc); swr_free(&a->swr); av_frame_free(&a->f); }
static int sound_open(Sound *a, AVFormatContext *o, AVStream *s) {
  AVCodecParameters *p = s->codecpar; if (p->codec_id == AV_CODEC_ID_AAC && p->extradata_size >= 2) { a->out = avformat_new_stream(o, 0); if (!a->out || avcodec_parameters_copy(a->out->codecpar, p) < 0) return -1; a->out->codecpar->codec_tag = 0; a->out->time_base = (AVRational) {1, p->sample_rate}; a->copy = 1; return 0; }
  if (!(a->dec = decoder(s, 1))) return 1; int i, ch = a->dec->channels > 1 ? 2 : 1, rate = a->dec->sample_rate, rates[] = {8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 0}; for (i = 0; rates[i] && rates[i] < rate; i++); rate = rates[i] ? rates[i] : 48000;
  AVCodec *c = avcodec_find_encoder(AV_CODEC_ID_AAC); if (!(a->enc = avcodec_alloc_context3(c))) return 1; a->enc->channels = ch; a->enc->channel_layout = av_get_default_channel_layout(ch); a->enc->sample_rate = rate; a->enc->sample_fmt = AV_SAMPLE_FMT_FLTP; a->enc->bit_rate = ch * (rate < 16000 ? 24000 : rate < 32000 ? 40000 : 64000); a->enc->time_base = (AVRational) {1, rate}; a->enc->flags |= AV_CODEC_FLAG_GLOBAL_HEADER; av_opt_set(a->enc->priv_data, "aac_coder", "fast", 0); if (avcodec_open2(a->enc, c, 0) < 0) return 1;
  a->swr = swr_alloc_set_opts(0, a->enc->channel_layout, AV_SAMPLE_FMT_FLTP, rate, a->dec->channel_layout ? a->dec->channel_layout : av_get_default_channel_layout(a->dec->channels), a->dec->sample_fmt, a->dec->sample_rate, 0, 0); if (!a->swr || swr_init(a->swr) < 0) return 1;
  a->f = av_frame_alloc(); if (!a->f) return 1; a->f->format = AV_SAMPLE_FMT_FLTP; a->f->channel_layout = a->enc->channel_layout; a->f->sample_rate = rate; a->f->nb_samples = a->enc->frame_size; if (av_frame_get_buffer(a->f, 0) < 0) return 1;
  if (!(a->out = avformat_new_stream(o, 0)) || avcodec_parameters_from_context(a->out->codecpar, a->enc) < 0) return -1; a->out->time_base = a->enc->time_base; return 0;
}

typedef struct { ISVCEncoder *e; SFrameBSInfo b; SSourcePicture p; uint8_t *yuv; AVStream *out; int64_t last; int hz; } Maker;
static void maker_shut(Maker *m) { if (m->e) { (*m->e)->Uninitialize(m->e); WelsDestroySVCEncoder(m->e); m->e = 0; } av_freep(&m->yuv); }
static int maker_open(Maker *m, AVFormatContext *o, int w, int h, int fps, int threads) {
  if (WelsCreateSVCEncoder(&m->e) || !m->e) return -1; int quiet = WELS_LOG_QUIET; (*m->e)->SetOption(m->e, ENCODER_OPTION_TRACE_LEVEL, &quiet); SEncParamExt q; (*m->e)->GetDefaultParams(m->e, &q);
  int rate = w * h * (fps > 20 ? 4 : 3); if (rate < 350000) rate = 350000; if (rate > 6000000) rate = 6000000; q.iUsageType = CAMERA_VIDEO_REAL_TIME; q.iPicWidth = w; q.iPicHeight = h; q.iTargetBitrate = rate; q.iMaxBitrate = UNSPECIFIED_BIT_RATE; q.iRCMode = RC_TIMESTAMP_MODE; q.fMaxFrameRate = fps; q.iTemporalLayerNum = 1; q.iSpatialLayerNum = 1; q.uiIntraPeriod = fps * 2; q.eSpsPpsIdStrategy = CONSTANT_ID; q.bEnableFrameSkip = 0; q.iComplexityMode = LOW_COMPLEXITY; q.iEntropyCodingModeFlag = 0; q.iMultipleThreadIdc = threads; q.bEnableAdaptiveQuant = 0; q.bEnableBackgroundDetection = 1; q.bEnableSceneChangeDetect = 1;
  SSpatialLayerConfig *l = q.sSpatialLayers; l->iVideoWidth = w; l->iVideoHeight = h; l->fFrameRate = fps; l->iSpatialBitrate = rate; l->iMaxSpatialBitrate = UNSPECIFIED_BIT_RATE; l->uiProfileIdc = PRO_BASELINE; l->bVideoSignalTypePresent = 1; l->uiVideoFormat = VF_UNDEF; l->bFullRange = 0; l->bColorDescriptionPresent = 1; l->uiColorPrimaries = CP_SMPTE170M; l->uiTransferCharacteristics = TRC_SMPTE170M; l->uiColorMatrix = CM_SMPTE170M; l->sSliceArgument.uiSliceMode = threads > 1 ? SM_FIXEDSLCNUM_SLICE : SM_SINGLE_SLICE; l->sSliceArgument.uiSliceNum = threads; if ((*m->e)->InitializeExt(m->e, &q)) return -1;
  int fmt = videoFormatI420; (*m->e)->SetOption(m->e, ENCODER_OPTION_DATAFORMAT, &fmt); memset(&m->b, 0, sizeof m->b); if ((*m->e)->EncodeParameterSets(m->e, &m->b)) return -1; int i, n = 0; for (i = 0; i < m->b.sLayerInfo[0].iNalCount; i++) n += m->b.sLayerInfo[0].pNalLengthInByte[i];
  if (!(m->out = avformat_new_stream(o, 0))) return -1; AVCodecParameters *p = m->out->codecpar; p->codec_type = AVMEDIA_TYPE_VIDEO; p->codec_id = AV_CODEC_ID_H264; p->width = w; p->height = h; p->format = AV_PIX_FMT_YUV420P; if (!(p->extradata = av_mallocz(n + AV_INPUT_BUFFER_PADDING_SIZE))) return -1; memcpy(p->extradata, m->b.sLayerInfo[0].pBsBuf, n); p->extradata_size = n; m->out->time_base = (AVRational) {1, 90000}; m->out->avg_frame_rate = (AVRational) {fps, 1};
  if (!(m->yuv = av_malloc(w * h * 3 / 2 + 64))) return -1;
  memset(&m->p, 0, sizeof m->p); m->p.iPicWidth = w; m->p.iPicHeight = h; m->p.iColorFormat = videoFormatI420; m->p.iStride[0] = w; m->p.iStride[1] = m->p.iStride[2] = w / 2; m->p.pData[0] = m->yuv; m->p.pData[1] = m->yuv + w * h; m->p.pData[2] = m->yuv + w * h * 5 / 4; m->last = -1; return 0;
}
/* Pixels to light and colour, the way video keeps them: one colour for every four pixels. */
static void planes(Maker *m, const uint32_t *s, int w, int h) {
  int x, y, i; uint8_t *l = m->p.pData[0], *u = m->p.pData[1], *v = m->p.pData[2];
  for (y = 0; y < h; y += 2, s += 2 * w, l += 2 * w) for (x = 0; x < w; x += 2) { uint32_t q[4] = {s[x], s[x + 1], s[x + w], s[x + w + 1]}; int r = 0, g = 0, b = 0; for (i = 0; i < 4; i++) { int a = q[i] >> 16 & 255, c = q[i] >> 8 & 255, d = q[i] & 255; l[x + (i & 1) + (i >> 1) * w] = (66 * a + 129 * c + 25 * d + 4224) >> 8; r += a; g += c; b += d; } *u++ = (112 * b - 38 * r - 74 * g + 131584) >> 10; *v++ = (112 * r - 94 * g - 18 * b + 131584) >> 10; }
}
static int make(Maker *m, AVFormatContext *o, const uint32_t *rgb, int w, int h, int64_t us, int64_t lasts) {
  planes(m, rgb, w, h); m->p.uiTimeStamp = us / 1000; memset(&m->b, 0, sizeof m->b); if ((*m->e)->EncodeFrame(m->e, &m->p, &m->b)) return -1; if (m->b.eFrameType == videoFrameTypeSkip || m->b.eFrameType == videoFrameTypeInvalid) return 0;
  int i, j, all = 0; for (i = 0; i < m->b.iLayerNum; i++) for (j = 0; j < m->b.sLayerInfo[i].iNalCount; j++) all += m->b.sLayerInfo[i].pNalLengthInByte[j]; AVPacket k; if (av_new_packet(&k, all) < 0) return -1; uint8_t *d = k.data; for (i = 0; i < m->b.iLayerNum; i++) { int c = 0; for (j = 0; j < m->b.sLayerInfo[i].iNalCount; j++) c += m->b.sLayerInfo[i].pNalLengthInByte[j]; memcpy(d, m->b.sLayerInfo[i].pBsBuf, c); d += c; }
  k.pts = k.dts = av_rescale(us, m->out->time_base.den, 1000000LL * m->out->time_base.num); if (k.dts <= m->last) k.pts = k.dts = m->last + 1; m->last = k.dts; k.duration = av_rescale(lasts, m->out->time_base.den, 1000000LL * m->out->time_base.num); k.stream_index = m->out->index; if (m->b.eFrameType == videoFrameTypeIDR) k.flags |= AV_PKT_FLAG_KEY; return av_interleaved_write_frame(o, &k);
}

/* 0 when it worked, 1 when it was stopped, below 0 when it couldn't. over: W*H pixels to put on top, or 0. fps: the most frames a second to keep. */
static int film(const char *from, const char *to, int most, int fps, int filter, int amount, const uint32_t *over, int oW, int oH, int fancy) {
  Video v; Sound a; Maker m; AVFormatContext *o = 0; AVPacket p; AVFrame *f = 0; Look *l = 0; uint32_t *s = 0, *d = 0; int r = -1, frames = 0, threads = fancy ? cores() : 1, last = 0; int64_t next = INT64_MIN; memset(&a, 0, sizeof a); memset(&m, 0, sizeof m); done = 0; halt = 0;
  if (open_video(&v, from, most) < 0) goto end; if (over && (oW != v.W || oH != v.H)) goto end;
  AVStream *vs = v.in->streams[v.vs]; double rate = av_q2d(vs->avg_frame_rate); if (!(rate > 1 && rate < 121)) rate = av_q2d(vs->r_frame_rate); if (!(rate > 1 && rate < 121)) rate = 30; if (rate > fps) rate = fps; int64_t step = (int64_t) (1000000 / rate);
  if (avformat_alloc_output_context2(&o, 0, "mp4", to) < 0 || maker_open(&m, o, v.W, v.H, (int) (rate + .5), threads) < 0) goto end;
  if (v.as >= 0) { int q = sound_open(&a, o, v.in->streams[v.as]); if (q < 0) goto end; if (q > 0) { sound_shut(&a); memset(&a, 0, sizeof a); v.as = -1; } }
  AVDictionary *opt = 0; av_dict_set(&opt, "movflags", "+faststart", 0); if (avio_open(&o->pb, to, AVIO_FLAG_WRITE) < 0) goto end; int hq = avformat_write_header(o, &opt); av_dict_free(&opt); if (hq < 0) goto end;
  size_t size = (size_t) v.W * v.H * 4 + 64; s = av_malloc(size); d = av_malloc(size); f = av_frame_alloc(); l = fx_open(v.W, v.H, filter, amount, threads); if (!s || !d || !f || !l) goto end; av_init_packet(&p); p.data = 0; p.size = 0;
  if (rate + 2 < av_q2d(vs->avg_frame_rate)) v.dec->skip_frame = AVDISCARD_NONREF; // a slow phone doesn't even look at frames it won't keep
  for (;;) {
    if (halt) { r = 1; goto end; } int e = last ? 0 : av_read_frame(v.in, &p); if (e < 0) last = 1;
    if (last || p.stream_index == v.vs) {
      e = avcodec_send_packet(v.dec, last ? 0 : &p); if (!last) av_packet_unref(&p); // a broken frame is left out
      while (!halt && avcodec_receive_frame(v.dec, f) >= 0) {
        int64_t t = f->best_effort_timestamp == AV_NOPTS_VALUE ? (next == INT64_MIN ? 0 : next) : av_rescale_q(f->best_effort_timestamp, vs->time_base, AV_TIME_BASE_Q) - v.start; if (t < 0) { av_frame_unref(f); continue; }
        if (next != INT64_MIN && t < next - step / 3) { av_frame_unref(f); continue; } next = next == INT64_MIN || t > next + step ? t + step : next + step;
        int ok = pixels(&v, f, s); av_frame_unref(f); if (ok < 0) goto end; uint32_t *z = s; if (filter) { fx_run(l, s, d, (int) (t / 1000)); z = d; } if (over) put(z, over, v.W * v.H);
        if (make(&m, o, z, v.W, v.H, t, step) < 0) goto end; frames++; if (v.length) { int64_t q = t * 1000 / v.length; done = q > 999 ? 999 : (int) q; }
      }
      if (last) break;
    } else if (p.stream_index == v.as) {
      AVStream *as = v.in->streams[v.as];
      if (a.copy) { int64_t off = av_rescale_q(v.start, AV_TIME_BASE_Q, as->time_base); if (p.pts != AV_NOPTS_VALUE) p.pts -= off; if (p.dts != AV_NOPTS_VALUE) p.dts -= off; av_packet_rescale_ts(&p, as->time_base, a.out->time_base); if (p.dts != AV_NOPTS_VALUE && a.began && p.dts <= a.next) p.pts = p.dts = a.next + 1; a.next = p.dts; a.began = 1; p.stream_index = a.out->index; p.pos = -1; int w = av_interleaved_write_frame(o, &p); av_packet_unref(&p); if (w < 0) goto end; }
      else { int w = avcodec_send_packet(a.dec, &p); av_packet_unref(&p); while (w >= 0 && avcodec_receive_frame(a.dec, f) >= 0) { if (!a.began) { a.began = 1; if (f->best_effort_timestamp != AV_NOPTS_VALUE) { int64_t q = av_rescale_q(f->best_effort_timestamp, as->time_base, AV_TIME_BASE_Q) - v.start; if (q > 0) a.next = av_rescale(q, a.enc->sample_rate, 1000000); } } w = sound_out(o, &a, f, 0); av_frame_unref(f); if (w < 0) goto end; } }
    } else av_packet_unref(&p);
  }
  if (halt) { r = 1; goto end; } if (!frames) goto end; if (a.enc) { if (sound_out(o, &a, 0, 1) < 0) goto end; avcodec_send_frame(a.enc, 0); if (drain(o, a.enc, a.out) < 0) goto end; }
  if (av_write_trailer(o) < 0) goto end; r = 0; done = 1000;
end:
  if (f) av_frame_free(&f); fx_close(l); av_free(s); av_free(d); maker_shut(&m); sound_shut(&a); if (o) { if (o->pb) { if (avio_closep(&o->pb) < 0) r = r ? r : -1; } avformat_free_context(o); } shut(&v); return r;
}
/* The first frame. Gives pixels to free with av_free. */
static uint32_t *first(const char *path, int most, int *w, int *h, int *ms) {
  Video v; AVPacket p; AVFrame *f = av_frame_alloc(); uint32_t *o = 0; int last = 0, tries = 0; halt = 0; if (open_video(&v, path, most) < 0 || !f) goto end; *w = v.W; *h = v.H; *ms = (int) (v.length / 1000); av_init_packet(&p); p.data = 0; p.size = 0;
  while (!o && tries++ < 4000) { if (!last && av_read_frame(v.in, &p) < 0) last = 1; if (!last && p.stream_index != v.vs) { av_packet_unref(&p); continue; } avcodec_send_packet(v.dec, last ? 0 : &p); if (!last) av_packet_unref(&p); if (avcodec_receive_frame(v.dec, f) >= 0) { o = av_malloc((size_t) v.W * v.H * 4 + 64); if (o && pixels(&v, f, o) < 0) av_freep(&o); break; } if (last) break; }
end: av_frame_free(&f); shut(&v); return o;
}

#ifndef TEST
#define J(t, n) JNIEXPORT t JNICALL Java_app_shake_zero_Film_##n
J(jint, count)(JNIEnv *e, jclass c) { return fx_count(); }
J(jstring, name)(JNIEnv *e, jclass c, jint i) { return (*e)->NewStringUTF(e, fx_name(i)); }
J(jint, done)(JNIEnv *e, jclass c) { return done; }
J(void, halt)(JNIEnv *e, jclass c) { halt = 1; }
/* Filters these pixels where they are. */
J(jboolean, look)(JNIEnv *e, jclass c, jintArray px, jint w, jint h, jint filter, jint amount, jint ms) {
  if (w < 2 || h < 2 || (*e)->GetArrayLength(e, px) < w * h) return 0; uint32_t *s = malloc((size_t) w * h * 4); Look *l = fx_open(w, h, filter, amount, cores()); int ok = s && l; if (ok) { (*e)->GetIntArrayRegion(e, px, 0, w * h, (jint *) s); jint *d = (*e)->GetIntArrayElements(e, px, 0); if (d) { fx_run(l, s, (uint32_t *) d, ms); (*e)->ReleaseIntArrayElements(e, px, d, 0); } else ok = 0; } fx_close(l); free(s); return ok;
}
/* width, height, milliseconds, then the pixels of the first frame. null if it can't be opened. */
J(jintArray, first)(JNIEnv *e, jclass c, jstring path, jint most) {
  const char *p = (*e)->GetStringUTFChars(e, path, 0); int n[3]; uint32_t *o = p ? first(p, most, n, n + 1, n + 2) : 0; if (p) (*e)->ReleaseStringUTFChars(e, path, p); if (!o) return 0; jintArray a = (*e)->NewIntArray(e, 3 + n[0] * n[1]); if (a) { (*e)->SetIntArrayRegion(e, a, 0, 3, n); (*e)->SetIntArrayRegion(e, a, 3, n[0] * n[1], (jint *) o); } av_free(o); return a;
}
J(jint, film)(JNIEnv *e, jclass c, jstring from, jstring to, jint most, jint fps, jint filter, jint amount, jintArray over, jint w, jint h, jboolean fancy) {
  if (over && (w < 1 || h < 1 || (*e)->GetArrayLength(e, over) < w * h)) return -1; uint32_t *o = 0; if (over) { if (!(o = malloc((size_t) w * h * 4))) return -1; (*e)->GetIntArrayRegion(e, over, 0, w * h, (jint *) o); }
  const char *a = (*e)->GetStringUTFChars(e, from, 0), *b = (*e)->GetStringUTFChars(e, to, 0); int r = a && b ? film(a, b, most, fps, filter, amount, o, w, h, fancy) : -1; if (a) (*e)->ReleaseStringUTFChars(e, from, a); if (b) (*e)->ReleaseStringUTFChars(e, to, b); free(o); return r;
}
#endif
