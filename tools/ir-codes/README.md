# AC codes for `:acfinder`

Regenerates `acfinder/src/main/assets/codes.json`. Needs g++ and Python 3.

```
git clone https://github.com/crankyoldgit/IRremoteESP8266   # built with 1e2f0f3ef0a93cbf2a8ddb2e95130f8f4c584b3f
git clone https://github.com/smartHomeHub/SmartIR           # built with 3dca407e3c475b57c02c08b97ae521a4ef0bbf43
./build.sh IRremoteESP8266 build
./make_asset.py build IRremoteESP8266 SmartIR ../../acfinder/src/main/assets/codes.json
```

- `gen.cpp` runs IRremoteESP8266 on the PC in its unit-test mode, records the pulses each format would send, and has the library's own receiver read them back.
- `make_asset.py` adds ten remotes recorded by SmartIR users, checks them with the same receiver, removes duplicates and puts the best guesses first.
- `"checked": true` in the JSON means the "on" signal read back as exactly on, cool, 24°C.
