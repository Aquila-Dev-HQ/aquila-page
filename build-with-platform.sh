#!/usr/bin/env bash
# Installs the Aquila platform into ~/.m2 and then builds this module against it. Run it after a change to the platform:
# the module's own build only sees what was last installed.
# The platform is expected next to this repository; AQUILA_CMS_DIR overrides where.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
cms="${AQUILA_CMS_DIR:-$here/../aquila-cms}"

echo "== aquila-cms (the platform), in $cms"
(cd "$cms" && mvn -q clean install)
echo "== aquila-page"
(cd "$here" && mvn -q clean install)
