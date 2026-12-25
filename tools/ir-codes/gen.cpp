// Prints, for every air conditioner protocol and model IRremoteESP8266 knows,
// the signal for "on, cool, 24 C, auto fan" and for "off":
//   protocol \t model \t hz \t decoded-on \t decoded-off \t on \t off
// where on/off are comma-separated mark/space microseconds, and decoded-* is
// what the library's own receiver reads back from the signal it just produced,
// as PROTOCOL/power/mode/temperature ("-" where it has no decoder for it).
#include <iostream>
#include <set>
#include <string>
#include "IRac.h"
#include "IRrecv.h"
#include "IRsend.h"
#include "IRutils.h"

IrTrace g_trace;

static stdAc::state_t state(decode_type_t protocol, int16_t model, bool power) {
  stdAc::state_t s;
  IRac::initState(&s, protocol, model, power, stdAc::opmode_t::kCool, 24, true,
                  stdAc::fanspeed_t::kAuto, stdAc::swingv_t::kOff,
                  stdAc::swingh_t::kOff, /*quiet*/ false, /*turbo*/ false,
                  /*econo*/ false, /*light*/ true, /*filter*/ false,
                  /*clean*/ false, /*beep*/ true, /*sleep*/ -1, /*clock*/ -1);
  return s;
}

static std::string readBack() {
  IRsendTest sender(0);
  IRrecv receiver(0);
  sender.makeDecodeResult();
  if (!receiver.decode(&sender.capture)) return "-";
  std::string out = typeToString(sender.capture.decode_type).c_str();
  stdAc::state_t s;
  IRac::initState(&s);
  if (!IRAcUtils::decodeToState(&sender.capture, &s)) return out;
  return out + (s.power ? "/on/" : "/off/") +
         IRac::opmodeToString(s.mode).c_str() + "/" +
         std::to_string(static_cast<int>(s.degrees));
}

static std::string join(const std::vector<uint32_t> &v) {
  std::string out;
  for (size_t i = 0; i < v.size(); i++) {
    if (i) out += ',';
    out += std::to_string(v[i]);
  }
  return out;
}

// With --decode: reads one comma-separated signal per line and prints what the
// library makes of it. Used to check recordings that came from elsewhere.
static int decodeLines() {
  std::string line, n;
  while (std::getline(std::cin, line)) {
    g_trace = IrTrace();
    std::stringstream in(line);
    while (std::getline(in, n, ',')) g_trace.us.push_back(std::stoul(n));
    std::cout << readBack() << std::endl;
  }
  return 0;
}

int main(int argc, char **) {
  if (argc > 1) return decodeLines();
  for (int p = 1; p <= kLastDecodeType; p++) {
    auto protocol = static_cast<decode_type_t>(p);
    if (!IRac::isProtocolSupported(protocol)) continue;
    std::set<std::string> seen;
    for (int16_t model = -1; model <= 8; model++) {
      if (model == 0) continue;
      std::string label;
      if (model > 0) {
        label = irutils::modelToStr(protocol, model).c_str();
        if (label == "UNKNOWN") continue;
      }
      IrTrace out[2];
      std::string decoded[2];
      for (int on = 0; on < 2; on++) {
        IRac ac(0);
        auto want = state(protocol, model, on), before = state(protocol, model, !on);
        g_trace = IrTrace();
        ac.sendAc(want, &before);
        out[on] = g_trace;
        decoded[on] = readBack();
      }
      std::string a = join(out[1].us), b = join(out[0].us);
      if (a.empty() || !seen.insert(a + "|" + b).second) continue;
      std::cout << typeToString(protocol).c_str() << '\t' << label << '\t'
                << out[1].hz << '\t' << decoded[1] << '\t' << decoded[0] << '\t'
                << a << '\t' << b << '\n';
    }
  }
}
