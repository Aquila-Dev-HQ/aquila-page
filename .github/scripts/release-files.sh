#!/bin/sh
# The files of a release for Maven Central, from the build to the upload. published.txt, next to this script, names the
# modules that are published. Each has its pom and, unless it is only a pom, a jar, its sources and its Javadoc.
#
#   release-files.sh collect <folder>        copies them there, after "verify" with the profile "release"
#   release-files.sh check <folder>          fails unless exactly these files are there, with the poms of this checkout
#   release-files.sh sign <folder>           signs each with gpg; the key's passphrase is in GPG_PASSPHRASE
#   release-files.sh list <folder>           shows each beside its signature; fails if one is missing or something is extra
#   release-files.sh bundle <folder> <zip>   makes the archive that Maven Central takes, with checksums
#
# <folder> and <zip> are full paths. Needs python3, to read XML.
set -eu
cd "$(dirname "$0")/../.."

refuse() {
    printf 'The files of the release: %s\n' "$1" >&2
    exit 1
}

# Prints "<module> <its folder> <file name> <where the build leaves it>" for each file.
expected() {
    while read -r module folder packaging; do
        case $module in '' | '#'*) continue ;; esac
        name=$module-$version
        echo "$module $folder $name.pom $folder/pom.xml"
        if [ "$packaging" = pom ]; then continue; fi
        for file in "$name.jar" "$name-sources.jar" "$name-javadoc.jar"; do
            echo "$module $folder $file $folder/target/$file"
        done
    done <.github/scripts/published.txt
}

# Fails unless the folder holds exactly the files named on standard input.
exactly() {
    names=$(LC_ALL=C sort)
    found=$(ls -A "$1" | LC_ALL=C sort)
    [ "$names" = "$found" ] || refuse "expected
$names
but found
$found"
    for file in $names; do
        if [ -L "$1/$file" ] || [ ! -f "$1/$file" ] || [ ! -s "$1/$file" ]; then refuse "$file is not a file or is empty"; fi
    done
}

collect() {
    mkdir "$1"
    expected | while read -r module folder file source; do
        [ -f "$source" ] || refuse "the build did not make $source"
        cp "$source" "$1/$file"
    done
    # A jar that is not in the list would be left out of the release without a word.
    expected | awk '$4 ~ /\/target\// { print $2 }' | sort -u | while read -r folder; do
        for jar in "$folder"/target/*.jar; do
            [ -f "$1/${jar##*/}" ] || refuse "$jar is not one of the files to publish"
        done
    done
}

check() {
    expected | awk '{ print $3 }' | exactly "$1"
    expected | while read -r module folder file source; do
        case $file in
            *.pom) cmp -s "$source" "$1/$file" || refuse "$file is not the $source of this commit" ;;
        esac
    done
    echo "All files of version $version are there, and nothing else."
}

# gpg reads the passphrase from its standard input. What it says is not shown, because it names the owner of the key.
sign() {
    [ -n "${GPG_PASSPHRASE:-}" ] || refuse "the secret GPG_PASSPHRASE is not set"
    check "$1"
    expected | while read -r module folder file source; do
        printf '%s\n' "$GPG_PASSPHRASE" | gpg --batch --quiet --pinentry-mode loopback --passphrase-fd 0 \
            --armor --detach-sign --output "$1/$file.asc" "$1/$file" >/dev/null 2>&1 || refuse "gpg could not sign $file"
        gpg --batch --verify "$1/$file.asc" "$1/$file" </dev/null >/dev/null 2>&1 || refuse "the signature of $file is wrong"
    done
    echo "Every file is signed."
}

list() {
    expected | awk '{ print $3; print $3 ".asc" }' | exactly "$1"
    expected | while read -r module folder file source; do echo "- $file, signature $file.asc"; done
}

# Maven Central wants the folders of a Maven repository, and checksums for the files but not for their signatures.
bundle() {
    list "$1" >/dev/null
    stage=$(mktemp -d)
    expected | while read -r module folder file source; do
        place=$stage/dev/aquila-cms/$module/$version
        mkdir -p "$place"
        cp "$1/$file" "$1/$file.asc" "$place/"
        for kind in md5 sha1 sha256 sha512; do
            sum=$("${kind}sum" <"$1/$file")
            printf '%s' "${sum%% *}" >"$place/$file.$kind"
        done
    done
    (cd "$stage" && zip -q -X -r "$2" dev)
    rm -rf "$stage"
    echo "Made ${2##*/}"
}

version=$(python3 -I -c '
import xml.etree.ElementTree as ElementTree
print(ElementTree.parse("pom.xml").getroot().findtext("{*}version", "").strip())')
[ -n "$version" ] || refuse "pom.xml has no version of its own"

case $# in 2 | 3) ;; *) refuse "say what to do, and with which folder" ;; esac
case $1 in
    collect | check | sign | list) "$1" "$2" ;;
    bundle) bundle "$2" "$3" ;;
    *) refuse "there is nothing called $1" ;;
esac
