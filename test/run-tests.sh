#!/bin/bash
# Developer test script (Linux/macOS). Simulates Windows by putting mock commands on the PATH.
set -e
cd "$(dirname "$0")/.."
chmod +x test/mockbin/* 2>/dev/null || true
rm -rf out-test && mkdir out-test
javac --release 21 -encoding UTF-8 -d out-test $(find src test -name '*.java')
PATH="$PWD/test/mockbin:$PATH" java -cp out-test com.ittoolbox.TestRunner
