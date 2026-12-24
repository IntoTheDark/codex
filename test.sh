#!/bin/bash
set -eu
cd "$(dirname "$0")"
export CLASSPATH='build/lib/*:build/META-INF/jars/*:build/classes:build/tests'
javac -proc:none -d build/tests tests/Sample.java
java -ea deco.Sample
