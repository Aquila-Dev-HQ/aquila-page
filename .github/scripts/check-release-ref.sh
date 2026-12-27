#!/bin/sh
# The first thing every job of a release does, with GitHub's GITHUB_REF_TYPE and GITHUB_REF_NAME and the workflow's
# REHEARSAL in the environment. It stops the job unless the run is for a tag, the tagged commit is on the branch main, and
# the tag fits the version in the files. Only a rehearsal may also run on a branch, where there is no tag to check.
#
# Needs the whole history: check out with "fetch-depth: 0".
set -eu
cd "$(dirname "$0")/../.."

if [ "$GITHUB_REF_TYPE" != tag ]; then
    if [ "$REHEARSAL" = true ]; then
        echo "A rehearsal on the branch $GITHUB_REF_NAME: there is no tag to check."
        exit 0
    fi
    echo "No release: this run is on a branch. Choose a tag, such as v0.1.0." >&2
    exit 1
fi
if ! git merge-base --is-ancestor HEAD refs/remotes/origin/main; then
    echo "No release: the commit of the tag $GITHUB_REF_NAME is not on the branch main. Push main first." >&2
    exit 1
fi
.github/scripts/check-release-version.sh "$GITHUB_REF_NAME"
