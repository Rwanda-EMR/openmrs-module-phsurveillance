#!/bin/bash
# Builds nothing: installs the built PH Surveillance omod on this PC's OpenMRS through the migration script
# (replaces an old Handover omod, updates configuration, restarts Tomcat).   sudo bash tools/formworkspace/install_local.sh
set -euo pipefail
cd "$(dirname "$0")/../.."
VERSION=$(sed -n "/<artifactId>phsurveillance<\/artifactId>/,/<\/version>/p" pom.xml | grep -m1 "<version>" | sed -E "s/.*<version>([^<]+)<.*/\1/")
OMOD=omod/target/phsurveillance-$VERSION.omod
[ -f "$OMOD" ] || { echo "Not built: $OMOD (run mvn package)"; exit 1; }
STAGE=$(mktemp -d); trap 'rm -rf "$STAGE"' EXIT
cp -r tools/package/install_phsurveillance.sh tools/package/config "$OMOD" "$STAGE/"
bash "$STAGE/install_phsurveillance.sh" ${1:---apply}
