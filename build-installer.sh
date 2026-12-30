#!/bin/sh
# Builds dist/Pochitto-Setup.exe with Java bundled. Needs makensis (apt install nsis) and pip.
set -e
cd "$(dirname "$0")"
work=$(mktemp -d)
pip download jdk4py --platform win_amd64 --only-binary=:all: --no-deps -q -d "$work"
unzip -q "$work"/jdk4py-*.whl -d "$work/x"
mv "$work/x/jdk4py/java-runtime" "$work/runtime"
rm -rf "$work/runtime/include"
rm -f "$work"/runtime/lib/*.lib
makensis -V2 "-DRUNTIME=$work/runtime" installer/pochitto.nsi
rm -rf "$work"
