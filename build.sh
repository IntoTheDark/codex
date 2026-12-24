#!/bin/bash
set -eu
cd "$(dirname "$0")"
mkdir -p build/classes
javac -proc:none --release 25 -encoding UTF-8 -cp 'build/lib/*:build/META-INF/jars/*' -d build/classes src/deco/*.java src/deco/input/*.java
jar cf build/deco-atlas.jar -C build/classes . -C resources . examples
