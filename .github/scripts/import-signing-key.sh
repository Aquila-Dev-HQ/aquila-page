#!/bin/sh
# Gives gpg the key that signs a release, from the environment variable GPG_PRIVATE_KEY (the text that
# "gpg --armor --export-secret-keys" prints). For a GitHub runner, which is thrown away afterwards:
# release-files.sh signs with gpg's default key, so this must be the only one.
#
# The key goes to gpg through a pipe and never stands in a command line. What gpg says is not shown, because it names
# the owner of the key.
set -eu

if [ -z "${GPG_PRIVATE_KEY:-}" ]; then
    echo "The secret GPG_PRIVATE_KEY is not set." >&2
    exit 1
fi
if ! printf '%s\n' "$GPG_PRIVATE_KEY" | gpg --batch --quiet --import >/dev/null 2>&1; then
    echo "gpg cannot read the key in the secret GPG_PRIVATE_KEY." >&2
    exit 1
fi
echo "The signing key is ready."
