#!/bin/sh
# Makes whichjava.jar. Needs a JDK, 11 to 25.
set -eu
cd "$(dirname "$0")"
rm -rf build whichjava.jar
mkdir -p build/main build/test
javac -Xlint:all,-options -Werror --release 8 -encoding UTF-8 -d build/main src/*.java
javac --release 8 -Xlint:-options -encoding UTF-8 -cp build/main -d build/test test/*.java
java -cp build/main:build/test WhichJavaTest
jar cfe whichjava.jar WhichJava -C build/main .
