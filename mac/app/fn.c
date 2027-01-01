/* Says 1 when the fn key goes down and 0 when it comes up, one per line. Only looks at that key's state, never at what's typed.
   Ends with the app. Works on macOS 10.9 and later. */
typedef int CGEventSourceStateID; typedef unsigned short CGKeyCode; typedef unsigned long long CGEventFlags; /* written out, so it builds without a Mac (see ../build.py) */
extern int getppid(void); extern int usleep(unsigned); extern long write(int, const void *, unsigned long);
extern _Bool CGEventSourceKeyState(CGEventSourceStateID, CGKeyCode);
extern CGEventFlags CGEventSourceFlagsState(CGEventSourceStateID);
/* Arrows, F-keys, home, end, page up/down and forward delete carry the same mark as fn, so they don't count. */
static const CGKeyCode LOOKALIKE[] = { 123, 124, 125, 126, 115, 116, 117, 119, 121, 122, 120, 99, 118, 96, 97, 98, 100, 101, 109, 103, 111 };
static int down(void) {
  if (CGEventSourceKeyState(0, 63) || CGEventSourceKeyState(1, 63)) return 1; /* 63: kVK_Function */
  if (!(CGEventSourceFlagsState(0) & 0x800000)) return 0;                     /* kCGEventFlagMaskSecondaryFn */
  for (unsigned i = 0; i < sizeof LOOKALIKE / sizeof *LOOKALIKE; i++) if (CGEventSourceKeyState(0, LOOKALIKE[i])) return 0;
  return 1;
}
int main(void) {
  int was = 0; int app = getppid();
  for (;;) { int is = down(); if (is != was) { was = is; if (write(1, is ? "1\n" : "0\n", 2) != 2) return 0; } if (getppid() != app) return 0; usleep(8000); }
}
