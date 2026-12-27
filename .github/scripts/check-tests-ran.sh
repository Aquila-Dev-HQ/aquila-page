#!/bin/sh
# Fails unless the tests of a report ran, all of them:
#
#   .github/scripts/check-tests-ran.sh target/failsafe-reports/TEST-<class>.xml
#
# The tests for PostgreSQL skip themselves where they find no Docker. On a developer's machine that is fine; here it would
# leave them out without anybody seeing it. Needs python3, to read XML.
set -eu

if [ ! -f "$1" ]; then
    echo "The tests did not run: there is no report ${1##*/}" >&2
    exit 1
fi
python3 -I - "$1" <<'PYTHON'
import sys
import xml.etree.ElementTree as ElementTree

suite = ElementTree.parse(sys.argv[1]).getroot()
tests, skipped = int(suite.get("tests")), int(suite.get("skipped"))
print(f"{suite.get('name')}: {tests} tests, {skipped} skipped")
if tests == 0 or skipped > 0:
    sys.exit("These tests must all run here. Does the runner have Docker?")
PYTHON
