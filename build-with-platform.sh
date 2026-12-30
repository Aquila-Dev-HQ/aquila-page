#!/usr/bin/env bash
# Only for building against a platform that is checked out next to this repository; otherwise Maven downloads the
# platform's release that pom.xml names, and "mvn clean install" is enough. This installs the checked-out platform into
# ~/.m2 and then builds this module. The module uses it only when pom.xml names the version that was installed.
# The platform is expected next to this repository; AQUILA_CMS_DIR overrides where.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
cms="${AQUILA_CMS_DIR:-$here/../aquila-cms}"

echo "== aquila-cms (the platform), in $cms"
(cd "$cms" && mvn -q clean install)
echo "== aquila-page"
(cd "$here" && mvn -q clean install)
