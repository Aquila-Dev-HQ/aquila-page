#!/bin/sh
# Uploads the archive of a release to Maven Central's portal and waits until it is checked there:
#
#   .github/scripts/upload-to-central.sh <zip> <name>
#
# It is not published: "publishingType=USER_MANAGED" makes it wait for a person, who publishes it in the portal. The access
# token is in CENTRAL_USERNAME and CENTRAL_PASSWORD. curl gets it through a pipe, so it never stands in a command line.
# Described at https://central.sonatype.org/publish/publish-portal-api/
#
# For a trial, CENTRAL_URL may name a server on this machine, and no other; CENTRAL_PAUSE is the wait between questions.
set -eu

fail() {
    printf '%s\n' "$1" >&2
    exit 1
}

central=${CENTRAL_URL:-https://central.sonatype.com}
case $central in
    https://central.sonatype.com) ;;
    http://127.0.0.1:*[!0-9]*) fail "CENTRAL_URL may only name this machine." ;;
    http://127.0.0.1:*) ;;
    *) fail "CENTRAL_URL may only name this machine." ;;
esac
[ -n "${CENTRAL_USERNAME:-}" ] || fail "The secret CENTRAL_USERNAME is not set."
[ -n "${CENTRAL_PASSWORD:-}" ] || fail "The secret CENTRAL_PASSWORD is not set."
zip=$1
name=$2
case $name in *[!A-Za-z0-9._-]*) fail "The name may hold only letters, digits, dots, hyphens and underscores." ;; esac
case $name in *-SNAPSHOT*) fail "A -SNAPSHOT version is never uploaded." ;; esac

token=$(printf '%s:%s' "$CENTRAL_USERNAME" "$CENTRAL_PASSWORD" | base64 | tr -d '\n')

# post <path> <more curl arguments>: prints the answer; fails if the server refuses.
post() {
    path=$1
    shift
    printf 'header = "Authorization: Bearer %s"\n' "$token" |
        curl --config - --silent --show-error --fail-with-body --request POST "$@" "$central/api/v1/publisher/$path"
}

id=$(post "upload?publishingType=USER_MANAGED&name=$name" --max-time 900 --form "bundle=@$zip") ||
    fail "The upload failed. Look in the portal before you try again. The answer was: $id"
case $id in
    '' | *[!0-9a-fA-F-]*) fail "Maven Central took the upload but gave no number for it. Look in the portal." ;;
esac
echo "Uploaded as $id. Waiting until it is checked."

pause=${CENTRAL_PAUSE:-10}
# Half an hour by the clock, however slow the answers are, so that this ends before the time limit of the job does.
end=$(($(date +%s) + 1800))
while [ "$(date +%s)" -lt "$end" ]; do
    # A question that fails is asked again; the upload is there all the same.
    answer=$(post "status?id=$id" --max-time 20) || answer='{}'
    state=$(printf '%s' "$answer" | python3 -I -c '
import json, sys
try:
    print(json.load(sys.stdin).get("deploymentState", ""))
except (ValueError, AttributeError):
    print("")')
    case $state in
        VALIDATED)
            echo "Checked. It waits in the portal and is not published."
            exit 0
            ;;
        FAILED) fail "Maven Central found something wrong: $answer" ;;
        PUBLISHING | PUBLISHED) fail "The upload is being published, which nobody asked for. Look in the portal at once." ;;
    esac
    sleep "$pause"
done
fail "Maven Central has not finished checking the upload $id. Look in the portal before you try again."
