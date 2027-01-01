#!/bin/bash
# Everything on a computer with Linux (WSL on Windows; plain Git Bash was not tried). Needs Java 17 or newer, Node 20 or newer, and ./gradlew --version once.
#   ci/core-tests/run.sh                  all cases
#   KNOWN=strict ci/core-tests/run.sh     known open bugs count as failures too
#   ONLY=W-5,P-1 ci/core-tests/run.sh     only the cases whose number begins like this
cd "$(dirname "$0")"; bad=0
bash phone/run.sh || bad=1
( cd web && { [ -d node_modules/playwright ] || { npm install --no-audit --no-fund --no-package-lock && npx playwright install chromium; }; } && node run.mjs ) || bad=1
node summary.mjs; exit $bad
