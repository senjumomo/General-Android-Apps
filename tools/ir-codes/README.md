# AC codes for `:acfinder`

Regenerates `acfinder/src/main/assets/codes.json`. Needs g++ and Python 3.

```
git clone https://github.com/crankyoldgit/IRremoteESP8266   # built with 1e2f0f3ef0a93cbf2a8ddb2e95130f8f4c584b3f
git clone https://github.com/ToniA/arduino-heatpumpir       # built with 965d71ea04534152e22e75f392be1339d2ba60ff
git clone https://github.com/smartHomeHub/SmartIR           # built with 3dca407e3c475b57c02c08b97ae521a4ef0bbf43
git clone https://github.com/Lucaslhm/Flipper-IRDB          # built with 677dcea60a8bcfb4071062bbb6bf518768505628
./build.sh IRremoteESP8266 arduino-heatpumpir build
./make_asset.py build IRremoteESP8266 SmartIR Flipper-IRDB ../../acfinder/src/main/assets/codes.json
```

- `gen.cpp` runs IRremoteESP8266 on the PC in its unit-test mode, records the pulses each format would send, and has the library's own receiver read them back. `build/gen --decode` reads any signal, one comma-separated line each, which is how to identify a recording shared from the app.
- `heatpumpir/` does the same for arduino-heatpumpir, which has no receiver.
- `make_asset.py` builds three rounds. Round 1 is every format IRremoteESP8266 can produce, plus ten recordings. Round 2 is only what the library's receiver does not recognise as a round 1 format, so its signals are unverified. Best guesses come first in each round.
- `mbo.py` writes round 3: seven remotes of MBO, which makes the Daytek AC.
- `"checked": true` in the JSON means the "on" signal read back as exactly on, cool, 24°C.
