#!/bin/sh
# Refuses a release that would be wrong, before anything is built or uploaded:
#
#   .github/scripts/check-release-version.sh v0.1.0
#
# The tag must be "v" and the version in pom.xml. The version of the parent, which is the platform's, may
# be another one, but aquila.version must be the same as the parent's, and nothing in pom.xml may be a -SNAPSHOT version.
# Needs python3, to read XML.
set -eu
cd "$(dirname "$0")/../.."

refuse() {
    printf 'No release: %s\n' "$1" >&2
    exit 1
}

# Prints every value in a pom.xml on a line of its own, such as "project/parent/version 0.1.0".
values() {
    python3 -I - "$1" <<'PYTHON'
import sys
import xml.etree.ElementTree as ElementTree


def show(element, path):
    path += element.tag.split("}")[-1]
    text = " ".join((element.text or "").split())
    if text:
        print(path, text)
    for child in element:
        show(child, path + "/")


show(ElementTree.parse(sys.argv[1]).getroot(), "")
PYTHON
}

# Snapshots change and disappear; a release that needs one would stop working.
refuse_snapshots() {
    snapshots=$(values "$1" | grep -i -e '-SNAPSHOT$' || :)
    [ -z "$snapshots" ] || refuse "$1 still names a snapshot: $snapshots"
}

[ $# -eq 1 ] || refuse "give the tag, such as v0.1.0"
tag=$1

version=$(values pom.xml | sed -n 's|^project/version ||p')
[ -n "$version" ] || refuse "pom.xml has no version of its own"
refuse_snapshots pom.xml
[ "$tag" = "v$version" ] || refuse "the tag is $tag, but the version in pom.xml is $version, whose tag is v$version"

# Both name the platform: one gives this module its settings, the other is the CMS it is built and tested against.
parent=$(values pom.xml | sed -n 's|^project/parent/version ||p')
platform=$(values pom.xml | sed -n 's|^project/properties/aquila\.version ||p')
[ "$platform" = "$parent" ] || refuse "aquila.version is $platform, but the version of the parent is $parent"

echo "The tag $tag fits the version in pom.xml."
