#!/bin/sh
set -e
cd "$(dirname "$0")"
rm -rf build
mkdir -p build
javac --release 17 -d build src/com/meter/ng/pc/MeterNgPc.java
jar --create --file ../dist/MeterNgPC.jar --main-class com.meter.ng.pc.MeterNgPc -C build .
