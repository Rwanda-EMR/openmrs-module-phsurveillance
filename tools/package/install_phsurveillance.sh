#!/bin/bash
# Installs PH Surveillance (module id phsurveillance; formerly Handover, id patienthandover) with its configuration.
#
#   sudo bash install_phsurveillance.sh            check only: shows what it would do, changes nothing
#   sudo bash install_phsurveillance.sh --apply    installs, restarts Tomcat and waits until OpenMRS has started
#
# Works on a server with the old Handover module (any version), an older PH Surveillance, or neither.
#  1. Checks the modules PH Surveillance needs (appframework, uiframework, uicommons, appui, rwandapharmacymanagement).
#  2. Old omods (handover-*, patienthandover-*, phsurveillance-*) are moved to modules/handover-old-versions/.
#  3. configuration/: files that name the old module (appframework JSON, roles/privileges CSV, global properties) get the
#     new addresses, ids and privilege names; patienthandover_*.json files are renamed phsurveillance_*.json.
#  4. configuration/appframework/coreapps/ gets the module's links (skipping any link the server already has elsewhere):
#       phsurveillance_app.json                     home page card "Patient Handover"
#       phsurveillance_home_extension.json          home page card Laboratory Reports
#       phsurveillance_deathreview_extension.json   patient dashboard: Maternal Death Notification / Reviews
#       phsurveillance_formworkspaces_extension.json  Form Workspaces links on the patient dashboard, System Administration tile
#  5. openmrs-runtime.properties: the signing pages (death review / handover signing by QR code) are added to
#     authentication.whiteList when that property is set (old addresses kept so links already sent keep working).
#  At its first start the module copies the old settings (patienthandover.* -> phsurveillance.*) and privileges
#  ("Patient Handover: ..." -> "PH Surveillance: ...", same roles) itself. Data tables (handover_*) are not touched.
# Everything changed is copied first to /root/phsurveillance-install-<time>/ (with changes.txt). Undo: see README.md.
set -euo pipefail
APPLY=0; [ "${1:-}" = "--apply" ] && APPLY=1
HERE="$(cd "$(dirname "$0")" && pwd)"
OMOD=$(ls "$HERE"/phsurveillance-*.omod 2>/dev/null | head -1 || true)
[ -n "$OMOD" ] || { echo "No phsurveillance-*.omod next to this script"; exit 1; }
[ "$(id -u)" = 0 ] || { echo "Run with sudo"; exit 1; }
command -v python3 >/dev/null || { echo "python3 is needed"; exit 1; }

DATA=""
for d in /var/lib/OpenMRS /usr/share/tomcat9/.OpenMRS /usr/share/tomcat8/.OpenMRS /usr/share/tomcat7/.OpenMRS /root/.OpenMRS /opt/openmrs; do
  [ -d "$d/modules" ] && ls "$d"/modules/*.omod >/dev/null 2>&1 && { DATA="$d"; break; }
done
[ -n "$DATA" ] || { echo "OpenMRS data folder (with modules/) not found"; exit 1; }
MODS="$DATA/modules"; CONF="$DATA/configuration"
RUNTIME=$(ls "$DATA"/*runtime.properties 2>/dev/null | head -1 || true)
TS=$(date +%Y%m%d-%H%M%S); BK=/root/phsurveillance-install-$TS
echo "OpenMRS data: $DATA"; echo "Installing:   $(basename "$OMOD")"; echo

echo "== required modules"
MISSING=""
for m in appframework uiframework uicommons appui rwandapharmacymanagement; do
  f=$(ls "$MODS"/$m-*.omod 2>/dev/null | head -1 || true)
  if [ -n "$f" ]; then echo "  ok      $(basename "$f")"; else echo "  MISSING $m"; MISSING="$MISSING $m"; fi
done

echo "== modules"
OLD=$(ls "$MODS"/handover-*.omod "$MODS"/patienthandover-*.omod "$MODS"/phsurveillance-*.omod 2>/dev/null || true)
if [ -n "$OLD" ]; then echo "$OLD" | sed 's/^/  replace: /'; else echo "  (no Handover / PH Surveillance installed: new install)"; fi

echo "== configuration"
[ -d "$CONF/appframework" ] || echo "  WARNING: $CONF/appframework not found: links will be put in $CONF/appframework/coreapps (create it)"
FILES=$( { grep -rlI -e "patienthandover" -e "Patient Handover:" -e "Patienthandover Privilege" \
           "$CONF/appframework" "$CONF/roles" "$CONF/privileges" "$CONF/globalproperties" 2>/dev/null || true; } \
         | grep -E "\.(json|csv|xml)$" || true)
if [ -n "$FILES" ]; then echo "$FILES" | sed 's/^/  rename old names in: /'; fi
for f in "$HERE"/config/appframework/coreapps/*.json; do
  t="$CONF/appframework/coreapps/$(basename "$f")"
  if [ -e "$t" ]; then echo "  update: $t"; else echo "  add:    $t"; fi
done

echo "== runtime properties"
WL=""
if [ -n "$RUNTIME" ] && grep -q "^authentication.whiteList=" "$RUNTIME"; then
  echo "  authentication.whiteList: add the PH Surveillance signing pages if missing"; WL=1
else
  echo "  authentication.whiteList not set: signing by QR code needs a login (set it later if wanted)"
fi

if [ "$APPLY" != 1 ]; then
  echo; [ -n "$MISSING" ] && echo "Install the missing modules first:$MISSING"
  echo "Check only. Run again with --apply to install."; exit 0
fi
[ -z "$MISSING" ] || { echo; echo "Stopped: missing modules:$MISSING"; exit 1; }

mkdir -p "$BK/modules" "$BK/configuration"
for f in $OLD; do cp -p "$f" "$BK/modules/"; done
[ -n "$RUNTIME" ] && cp -p "$RUNTIME" "$BK/"
[ -d "$CONF/appframework" ] && cp -rp "$CONF/appframework" "$BK/configuration/"
for d in roles privileges globalproperties; do [ -d "$CONF/$d" ] && cp -rp "$CONF/$d" "$BK/configuration/"; done
touch "$BK/changes.txt"

mkdir -p "$MODS/handover-old-versions"
for f in $OLD; do mv -v "$f" "$MODS/handover-old-versions/$(basename "$f" .omod)-replaced-$TS.omod" | tee -a "$BK/changes.txt"; done
cp -v "$OMOD" "$MODS/" | tee -a "$BK/changes.txt"; chown --reference="$MODS" "$MODS/$(basename "$OMOD")"

mkdir -p "$CONF/appframework/coreapps"
python3 - "$CONF" "$HERE/config/appframework/coreapps" $FILES <<'PY' | tee -a "$BK/changes.txt"
import glob, json, os, re, sys
conf, pkg, old_files = sys.argv[1], sys.argv[2], sys.argv[3:]
privs = ["Manage Form Workspaces", "View All Providers", "Complete Tasks", "Export Reports", "Form Workspaces", "View Reports",
         "Death Review", "Administer", "Receive", "Create", "Manage", "Cancel", "View", "Edit"]
# 1. old names in the server's own files
for path in old_files:
    s = open(path, encoding="utf-8").read(); o = s
    for p in privs:
        s = re.sub(re.escape("Patient Handover: " + p) + r"(?![A-Za-z])", "PH Surveillance: " + p, s)
    s = s.replace("Patienthandover Privilege", "PH Surveillance Privilege").replace("patienthandover", "phsurveillance")
    if s != o:
        open(path, "w", encoding="utf-8").write(s); print("updated", path)
    base = os.path.basename(path)
    if base.startswith("patienthandover"):
        new = os.path.join(os.path.dirname(path), "phsurveillance" + base[len("patienthandover"):])
        if os.path.exists(new):
            os.rename(path, path + ".replaced"); print("old file kept aside", path + ".replaced")
        else:
            os.rename(path, new); print("renamed", path, "->", new)

# 1b. home page: "Laboratory Data" card is named "Laboratory Reports"; the "Under 5 Death Review" card is removed
#     (Under 5 Death Review stays on the patient dashboard of children under 5)
HOME = "org.openmrs.referenceapplication.homepageLink"
for path in sorted(glob.glob(os.path.join(conf, "appframework", "**", "*.json"), recursive=True)):
    try:
        doc = json.load(open(path, encoding="utf-8"))
    except Exception:
        continue
    changed = False
    def home_fix(lst):
        global changed
        out = []
        for x in lst:
            if isinstance(x, dict) and x.get("extensionPointId") == HOME:
                url = str(x.get("url") or "")
                if url.split("?")[0].split("#")[0] == "phsurveillance/deathReviews.page":
                    print("home page card removed:", x.get("label"), "(" + path + ")"); changed = True
                    continue
                if url.startswith("phsurveillance/laboratoryData.page") and x.get("label") != "Laboratory Reports":
                    x["label"] = "Laboratory Reports"; changed = True
                    print("home page card renamed Laboratory Reports (" + path + ")")
            if isinstance(x, dict) and isinstance(x.get("extensions"), list):
                x["extensions"] = home_fix(x["extensions"])
            out.append(x)
        return out
    new_doc = home_fix(doc if isinstance(doc, list) else [doc])
    if changed:
        json.dump(new_doc if isinstance(doc, list) else new_doc[0], open(path, "w", encoding="utf-8"), indent=4)

# 2. the module's links: skip a link whose id, or extension point + address, the server has in another file
def extensions(doc):
    out = []
    for e in doc if isinstance(doc, list) else [doc]:
        if isinstance(e, dict):
            out.append(e)
            out.extend(x for x in e.get("extensions", []) if isinstance(x, dict))
    return out
def key(x):
    return (x.get("extensionPointId"), x.get("url"))
def load(path):
    try:
        return json.load(open(path, encoding="utf-8"))
    except Exception:
        return None
coreapps = os.path.join(conf, "appframework", "coreapps")
for src in sorted(glob.glob(os.path.join(pkg, "*.json"))):
    target = os.path.join(coreapps, os.path.basename(src))
    ids, keys = set(), set()
    for other in glob.glob(os.path.join(conf, "appframework", "**", "*.json"), recursive=True):
        if os.path.abspath(other) == os.path.abspath(target):
            continue
        doc = load(other)
        for x in extensions(doc) if doc is not None else []:
            if x.get("id"): ids.add(x["id"])
            if x.get("url"): keys.add(key(x))
    doc = load(src)
    def keep(x):
        return x.get("id") not in ids and not (x.get("url") and key(x) in keys)
    if isinstance(doc, list) and doc and "extensions" in doc[0]:      # an app with its extensions
        for app in doc:
            skipped = [x.get("id") for x in app["extensions"] if not keep(x)]
            app["extensions"] = [x for x in app["extensions"] if keep(x)]
            for s in skipped: print("skipped (the server has it already):", s)
        doc = [a for a in doc if a["extensions"] and a.get("id") not in ids]
    else:
        skipped = [x.get("id") for x in doc if not keep(x)]
        for s in skipped: print("skipped (the server has it already):", s)
        doc = [x for x in doc if keep(x)]
    if doc:
        existed = os.path.exists(target)
        json.dump(doc, open(target, "w", encoding="utf-8"), indent=4)
        print(("updated " if existed else "added ") + target)
    elif os.path.exists(target):
        os.rename(target, target + ".replaced"); print("not needed (server has these links elsewhere), kept aside:", target + ".replaced")
PY
chown -R --reference="$CONF" "$CONF/appframework/coreapps" 2>/dev/null || true

if [ -n "$WL" ]; then
  python3 - "$RUNTIME" <<'PY' | tee -a "$BK/changes.txt"
import sys
p = sys.argv[1]; lines = open(p, encoding="utf-8").read().split("\n")
need = ["/module/phsurveillance/deathReviewSign.form", "/module/phsurveillance/handoverSign.form", "/module/phsurveillance/handoverSignLink.form"]
for i, l in enumerate(lines):
    if l.startswith("authentication.whiteList="):
        items = [x.strip() for x in l.split("=", 1)[1].split(",") if x.strip()]
        added = [n for n in need if n not in items]
        if added:
            lines[i] = "authentication.whiteList=" + ",".join(items + added); print("whiteList added:", ", ".join(added))
open(p, "w", encoding="utf-8").write("\n".join(lines))
PY
fi

SVC=$(systemctl list-units --type=service --all 2>/dev/null | grep -o -E "tomcat[0-9]*\.service" | head -1 || true)
echo; echo "Backup and list of changes: $BK"
if [ -z "$SVC" ]; then echo "Restart Tomcat now."; exit 0; fi
START=$(date "+%Y-%m-%d %H:%M:%S")
echo "Restarting $SVC (stopping can take up to 2 minutes when background tasks are busy)..."
systemctl restart "$SVC"
LOG="$DATA/openmrs.log"; LINES=$(wc -l < "$LOG" 2>/dev/null || echo 0)
for i in $(seq 1 90); do
  sleep 10
  if journalctl -u "$SVC" --since "$START" --no-pager 2>/dev/null | grep -q "Server startup in"; then break; fi
  if grep -q "Server startup in" "$(ls -t /var/log/${SVC%.service}/catalina*.log 2>/dev/null | head -1)" 2>/dev/null \
     && [ "$(stat -c %Y "$(ls -t /var/log/${SVC%.service}/catalina*.log | head -1)")" -gt "$(date -d "$START" +%s)" ]; then break; fi
  [ $((i % 6)) = 0 ] && echo "  still starting ($((i / 6)) min)..."
done
journalctl -u "$SVC" --since "$START" --no-pager 2>/dev/null | grep -o "Server startup in.*" | tail -1 || true
if [ -f "$LOG" ]; then
  NEW=$(tail -n +"$((LINES + 1))" "$LOG" 2>/dev/null || true)
  if echo "$NEW" | grep -qiE "phsurveillance.*(failed|error|exception)|(failed|unable) to start.*phsurveillance"; then
    echo "PH Surveillance messages in $LOG:"; echo "$NEW" | grep -iE "phsurveillance" | grep -iE "error|fail|exception" | head -15
  else
    echo "No PH Surveillance errors in the log. Open OpenMRS and check the home page and a patient dashboard."
  fi
fi
