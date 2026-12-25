#!/bin/bash
# Replaces the Handover module (id patienthandover) with PH Surveillance (id phsurveillance) on this server.
#
#   sudo bash migrate_to_phsurveillance.sh            check only: shows what would change
#   sudo bash migrate_to_phsurveillance.sh --apply    does it, then restarts Tomcat
#
# - modules/handover-*.omod (and patienthandover-*.omod) are moved to modules/handover-old-versions/, the
#   phsurveillance-*.omod next to this script is installed. Data tables (handover_*) stay as they are.
# - The module copies its settings patienthandover.* -> phsurveillance.* and the privileges
#   "Patient Handover: ..." -> "PH Surveillance: ..." (same roles) itself at its first start (changeset 061).
# - configuration/: appframework JSON (dashboard links, home page apps), roles/privileges CSV and global property
#   files get the new addresses, ids and privilege names; patienthandover_*.json files are renamed phsurveillance_*.json.
#   The Form Workspaces link file is added. The home page card keeps its label "Patient Handover".
# - openmrs-runtime.properties: the signing pages in authentication.whiteList get the new address too (old kept,
#   so links already sent keep working).
# Everything changed is copied first to /root/phsurveillance-migration-<time>/ (and listed in its changes.txt).
set -euo pipefail
APPLY=0; [ "${1:-}" = "--apply" ] && APPLY=1
HERE="$(cd "$(dirname "$0")" && pwd)"
OMOD=$(ls "$HERE"/phsurveillance-*.omod 2>/dev/null | head -1 || true)
[ -n "$OMOD" ] || { echo "No phsurveillance-*.omod next to this script"; exit 1; }
[ "$(id -u)" = 0 ] || { echo "Run with sudo"; exit 1; }

DATA=""
for d in /var/lib/OpenMRS /usr/share/tomcat9/.OpenMRS /usr/share/tomcat8/.OpenMRS /usr/share/tomcat7/.OpenMRS /root/.OpenMRS /opt/openmrs; do
  [ -d "$d/modules" ] && ls "$d"/modules/*.omod >/dev/null 2>&1 && { DATA="$d"; break; }
done
[ -n "$DATA" ] || { echo "OpenMRS data folder (with modules/) not found"; exit 1; }
MODS="$DATA/modules"; CONF="$DATA/configuration"
RUNTIME=$(ls "$DATA"/*runtime.properties 2>/dev/null | head -1 || true)
TS=$(date +%Y%m%d-%H%M%S); BK=/root/phsurveillance-migration-$TS
echo "OpenMRS data: $DATA"; echo "New module:   $(basename "$OMOD")"; echo

echo "== modules"
OLD=$(ls "$MODS"/handover-*.omod "$MODS"/patienthandover-*.omod 2>/dev/null || true)
echo "${OLD:-  (no old Handover omod)}" | sed 's/^/  remove: /'
ls "$MODS"/phsurveillance-*.omod 2>/dev/null | sed 's/^/  replace: /' || true

echo "== configuration files"
FILES=$( { grep -rlI -e "patienthandover" -e "Patient Handover:" -e "Patienthandover Privilege" \
           "$CONF/appframework" "$CONF/roles" "$CONF/privileges" "$CONF/globalproperties" 2>/dev/null || true; } \
         | grep -E "\.(json|csv|xml)$" || true)
echo "${FILES:-  (none)}" | sed 's/^/  update: /'
echo "== runtime properties"
if [ -n "$RUNTIME" ] && grep -q "^authentication.whiteList=.*patienthandover" "$RUNTIME"; then echo "  whiteList: add /module/phsurveillance/ signing pages"; else echo "  (nothing)"; fi
[ "$APPLY" = 1 ] || { echo; echo "Check only. Run again with --apply to do it."; exit 0; }

mkdir -p "$BK/modules" "$BK/configuration"
for f in $OLD; do cp -p "$f" "$BK/modules/"; done
[ -n "$RUNTIME" ] && cp -p "$RUNTIME" "$BK/"
for f in $FILES; do mkdir -p "$BK/configuration/$(dirname "${f#$CONF/}")"; cp -p "$f" "$BK/configuration/${f#$CONF/}"; done

mkdir -p "$MODS/handover-old-versions"
for f in $OLD; do mv -v "$f" "$MODS/handover-old-versions/$(basename "$f" .omod)-replaced-$TS.omod" | tee -a "$BK/changes.txt"; done
for f in "$MODS"/phsurveillance-*.omod; do [ -e "$f" ] && mv -v "$f" "$MODS/handover-old-versions/$(basename "$f" .omod)-$TS.omod" | tee -a "$BK/changes.txt"; done
cp -v "$OMOD" "$MODS/" | tee -a "$BK/changes.txt"; chown --reference="$MODS" "$MODS/$(basename "$OMOD")"

python3 - "$CONF" $FILES <<'PY' | tee -a "$BK/changes.txt"
import os, re, sys
conf = sys.argv[1]
privs = ["Manage Form Workspaces", "View All Providers", "Complete Tasks", "Export Reports", "Form Workspaces", "View Reports",
         "Death Review", "Administer", "Receive", "Create", "Manage", "Cancel", "View", "Edit"]
for path in sys.argv[2:]:
    s = open(path, encoding="utf-8").read(); o = s
    for p in privs:
        s = re.sub(re.escape("Patient Handover: " + p) + r"(?![A-Za-z])", "PH Surveillance: " + p, s)
    s = s.replace("Patienthandover Privilege", "PH Surveillance Privilege").replace("patienthandover", "phsurveillance")
    if s != o:
        open(path, "w", encoding="utf-8").write(s); print("updated", path)
    base = os.path.basename(path)
    if base.startswith("patienthandover"):
        new = os.path.join(os.path.dirname(path), "phsurveillance" + base[len("patienthandover"):])
        os.rename(path, new); print("renamed", path, "->", new)
PY
if [ -d "$CONF/appframework/coreapps" ]; then
  cp -v "$HERE/phsurveillance_formworkspaces_extension.json" "$CONF/appframework/coreapps/" | tee -a "$BK/changes.txt"
  chown --reference="$CONF/appframework/coreapps" "$CONF/appframework/coreapps/phsurveillance_formworkspaces_extension.json"
fi
if [ -n "$RUNTIME" ] && grep -q "^authentication.whiteList=.*patienthandover" "$RUNTIME"; then
  python3 - "$RUNTIME" <<'PY' | tee -a "$BK/changes.txt"
import sys
p = sys.argv[1]; lines = open(p, encoding="utf-8").read().split("\n")
for i, l in enumerate(lines):
    if l.startswith("authentication.whiteList="):
        items = [x for x in l.split("=", 1)[1].split(",") if x.strip()]
        for x in list(items):
            if "/module/patienthandover/" in x:
                n = x.replace("/module/patienthandover/", "/module/phsurveillance/")
                if n not in items:
                    items.append(n)
        lines[i] = "authentication.whiteList=" + ",".join(items); print("whiteList:", lines[i])
open(p, "w", encoding="utf-8").write("\n".join(lines))
PY
fi
SVC=$(systemctl list-units --type=service --all 2>/dev/null | grep -o -E "tomcat[0-9]*\.service" | head -1 || true)
echo; echo "Backup and list of changes: $BK"
if [ -n "$SVC" ]; then systemctl restart "$SVC" && echo "Restarted $SVC. Wait for OpenMRS to start (first start copies settings and privileges)."; else echo "Restart Tomcat now."; fi
