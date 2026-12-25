// Prints "on, cool, 24 C" and "off" for each arduino-heatpumpir model named on
// the command line: model \t hz \t on \t off, in microseconds.
#include <iostream>
#include <memory>
#include <string>
#include <vector>
#include "AIRWAYHeatpumpIR.h"
#include "BGHHeatpumpIR.h"
#include "HeatpumpIRFactory.h"
#include "R51MHeatpumpIR.h"
#include "VaillantHeatpumpIR.h"

struct Recorder : IRSender {
  std::vector<long> us;
  int hz = 38000;
  Recorder() : IRSender(0) {}
  void setFrequency(int f) override { hz = f < 1000 ? f * 1000 : f; }
  void mark(int t) override {
    if (t <= 0) return;
    if (us.size() & 1) us.back() += t; else us.push_back(t);
  }
  void space(int t) override {
    if (t <= 0 || us.empty()) return;
    if (us.size() & 1) us.push_back(t); else us.back() += t;
  }
};

// These four exist in the library but its factory does not list them.
static HeatpumpIR *create(const std::string &name) {
  if (name == "airway") return new AIRWAYHeatpumpIR();
  if (name == "bgh") return new BGHHeatpumpIR();
  if (name == "r51m") return new R51MHeatpumpIR();
  if (name == "vaillant") return new VaillantHeatpumpIR();
  return HeatpumpIRFactory::create(name.c_str());
}

int main(int argc, char **argv) {
  for (int i = 1; i < argc; i++) {
    std::unique_ptr<HeatpumpIR> pump(create(argv[i]));
    if (!pump) continue;
    std::cout << argv[i];
    for (int on = 1; on >= 0; on--) {
      Recorder r;
      pump->send(r, on ? POWER_ON : POWER_OFF, MODE_COOL, FAN_AUTO, 24, VDIR_AUTO, HDIR_AUTO);
      if (on) std::cout << '\t' << r.hz;
      for (size_t k = 0; k < r.us.size(); k++) std::cout << (k ? ',' : '\t') << r.us[k];
    }
    std::cout << '\n';
  }
}
