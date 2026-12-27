#!/bin/sh
# Prints what to check out of the platform's repository to get the version that pom.xml names as its parent: the tag of
# a released version, or main for a -SNAPSHOT one. Needs python3, to read XML.
set -eu
cd "$(dirname "$0")/../.."

version=$(python3 -I -c '
import xml.etree.ElementTree as ElementTree
print(ElementTree.parse("pom.xml").getroot().findtext("{*}parent/{*}version", "").strip())')
case $version in
    '') echo "pom.xml names no version of its parent" >&2; exit 1 ;;
    *-SNAPSHOT) echo main ;;
    *) echo "v$version" ;;
esac
