// Stands in for IRremoteESP8266's own test/IRsend_test.h, which its sources
// include when built with UNIT_TEST. Instead of driving a pin, every mark and
// space is appended to a global trace that gen.cpp reads after each send.
#pragma once
#define __STDC_LIMIT_MACROS
#include <stdint.h>
#include <iostream>
#include <sstream>
#include <string>
#include <vector>
#include "IRrecv.h"
#include "IRsend.h"
#include "IRtimer.h"

struct IrTrace {
  std::vector<uint32_t> us;  // mark, space, mark, space... in microseconds
  uint32_t hz = 0;
};
extern IrTrace g_trace;
extern uint32_t _IRtimer_unittest_now;

class IRsendTest : public IRsend {
 public:
  decode_results capture;
  explicit IRsendTest(uint16_t pin, bool inverted = false, bool mod = true)
      : IRsend(pin, inverted, mod) {}

  void reset() { g_trace = IrTrace(); }

  void makeDecodeResult(uint16_t = 0) {
    static uint16_t raw[10000];
    for (auto &r : raw) r = 0;
    for (size_t i = 0; i < g_trace.us.size() && i < 9998; i++) {
      uint32_t ticks = g_trace.us[i] / kRawTick;
      raw[i + 1] = ticks > UINT16_MAX ? UINT16_MAX : ticks;
    }
    capture.decode_type = UNKNOWN;
    capture.bits = 0;
    capture.rawlen = g_trace.us.size() + 1;
    capture.overflow = false;
    capture.repeat = false;
    capture.address = capture.command = capture.value = 0;
    capture.rawbuf = raw;
  }

  uint16_t mark(uint16_t usec) {
    IRtimer::add(usec);
    auto &t = g_trace.us;
    if (t.size() & 1) t.back() += usec; else t.push_back(usec);
    if (!g_trace.hz) g_trace.hz = _freq_unittest;
    return 0;
  }

  void space(uint32_t usec) {
    IRtimer::add(usec);
    auto &t = g_trace.us;
    if (t.empty()) return;  // Silence before the first mark carries nothing.
    if (t.size() & 1) t.push_back(usec); else t.back() += usec;
  }
};
