"""Builds the Handover Module User Guide 2.7.5 from the 2.7.4 guide by editing its WordprocessingML in place.

Usage: unzip docs/Handover_Module_User_Guide_2.7.4.docx into a directory, run
    python3 tools/update_user_guide_275.py <directory>
and zip the directory again as docs/Handover_Module_User_Guide_2.7.5.docx.

Documents the 2.7.5 changes: which patients Make Patient Handover lists for a ward (admission based, one ward per
patient, as the O3 ward app) with its two new settings, and the simpler Laboratory report 10 (results entered per
lab staff).

Only the Python standard library is used. Paragraphs and table rows are added by cloning an existing paragraph or row
and replacing its text, so the formatting of the guide is kept.
"""
import re
import sys
from xml.sax.saxutils import escape

SRC = sys.argv[1]
OLD_VERSION = '2.7.4'
VERSION = '2.7.5'

path = SRC + '/word/document.xml'
doc = open(path, encoding='utf-8').read()

T_RUN = re.compile(r'(<w:t(?: [^>]*)?>)([^<]*)(</w:t>)')
TC = re.compile(r'<w:tc[ >].*?</w:tc>', re.S)


def find_once(needle):
    count = doc.count(needle)
    if count != 1:
        raise SystemExit('anchor %r found %d times' % (needle, count))
    return doc.index(needle)


def bounds(anchor, open_tag, close_tag):
    i = find_once(anchor)
    start = max(doc.rfind(open_tag + '>', 0, i), doc.rfind(open_tag + ' ', 0, i))
    end = doc.index(close_tag, i) + len(close_tag)
    return start, end


def set_text(xml, text):
    """Puts text in the first run of xml (keeping its formatting) and empties the other runs."""
    first = [True]

    def sub(m):
        value = text if first[0] else ''
        first[0] = False
        return '<w:t xml:space="preserve">' + escape(value) + m.group(3)

    out = T_RUN.sub(sub, xml)
    if first[0]:
        raise SystemExit('no text run in %r' % xml[:200])
    return out


def para(anchor):
    s, e = bounds(anchor, '<w:p', '</w:p>')
    return doc[s:e]


def insert_after(anchor, xml):
    global doc
    s, e = bounds(anchor, '<w:p', '</w:p>')
    doc = doc[:e] + xml + doc[e:]


def retext(anchor, text):
    global doc
    s, e = bounds(anchor, '<w:p', '</w:p>')
    doc = doc[:s] + set_text(doc[s:e], text) + doc[e:]


def row_with(anchor, cells):
    s, e = bounds(anchor, '<w:tr', '</w:tr>')
    row = doc[s:e]
    found = TC.findall(row)
    if len(found) != len(cells):
        raise SystemExit('row has %d cells, %d texts given' % (len(found), len(cells)))
    it = iter(cells)
    return TC.sub(lambda m: set_text(m.group(0), next(it)), row)


def clone_row_after(anchor, *cells):
    global doc
    new = row_with(anchor, cells)
    s, e = bounds(anchor, '<w:tr', '</w:tr>')
    doc = doc[:e] + new + doc[e:]


# ----------------------------------------------------------------------------------------------------------
# Version (the 2.7.4 what's-new row keeps its version)
# ----------------------------------------------------------------------------------------------------------
KEEP = 'Pathology in the Maternity flash report (2.7.4)'
doc = doc.replace(KEEP, '\0KEEP\0').replace(OLD_VERSION, VERSION).replace('\0KEEP\0', KEEP)

# ----------------------------------------------------------------------------------------------------------
# Section 4: which patients the worklist lists
# ----------------------------------------------------------------------------------------------------------
retext('Make Patient Handover lists patients who have an active visit at the current login location',
       'Make Patient Handover lists the patients who are currently in the ward of the login location (or one of its '
       'departments) and who have any record in OpenMRS in the last few days. Each patient is listed in one ward '
       'only:')
BULLET = para('View all shows every patient on one page')
insert_after('Make Patient Handover lists the patients who are currently in the ward',
             ''.join(set_text(BULLET, b) for b in [
                 'Admitted or transferred into a ward: the patient is listed in that ward, wherever their latest record '
                 'was saved. A progress note saved at the hospital level, or a prescription saved in another ward or '
                 'in the operating theatre, does not move the patient. A mother admitted to Maternity is not listed in '
                 'Neonatology.',
                 'Admitted only at the hospital (parent) location, or never admitted (for example in Emergency): the '
                 'patient is listed where their latest record was saved.',
                 'Discharged: the patient leaves the ward list.',
                 'The same admissions are used by the OpenMRS 3 ward app, so both show the same admitted patients. The '
                 'ward app also keeps patients who left without a recorded discharge; the handover list leaves them out '
                 'once nothing has been recorded for them in the last few days.',
             ]))
retext('Set Admitted from and Admitted to.',
       '3. Set Recent encounters (days): how many days back a record must exist for the patient to be listed. The '
       'default is 4 days.')
retext('The automatic IPD worklist uses active, admitted patients',
       'The automatic worklist lists patients admitted or transferred into the ward (as the OpenMRS 3 ward app), or '
       'last seen there when they have no ward admission, who have any record in the recent days. Each patient is in '
       'one ward only. A clinically appropriate patient absent from the automatic list may be added manually.')
retext('Widen Admitted from/to, check the latest encounter and admission state',
       'Check that the patient was admitted or transferred into this ward and has a record in the recent days; '
       'increase Recent encounters (days), or use manual add after clinical verification.')

# ----------------------------------------------------------------------------------------------------------
# Global properties
# ----------------------------------------------------------------------------------------------------------
clone_row_after('>patienthandover.sbar.episodeGapHours<', 'patienthandover.ward.admissionEncounterTypes',
                'Admission, admission Clinical and Bill, Transfer',
                'Encounter type UUIDs that put a patient in a ward. The worklist lists a patient in the ward of the '
                'latest of these in the open visit. Admissions at a parent location do not choose a ward. Empty: '
                'patients are listed where their latest record was saved.')
clone_row_after('>patienthandover.ward.admissionEncounterTypes<', 'patienthandover.ward.dischargeEncounterTypes',
                'Discharge Clinical and Bill, In-Patient Discharge encounter',
                'Encounter type UUIDs that end a ward stay; a discharged patient leaves the ward list.')

# ----------------------------------------------------------------------------------------------------------
# Section 11: verification
# ----------------------------------------------------------------------------------------------------------
insert_after('Patient, pharmacy, trolley, and equipment reports filter correctly',
             set_text(para('Patient, pharmacy, trolley, and equipment reports filter correctly'),
                      'Make Patient Handover in Neonatology lists the admitted babies with a recent record, including '
                      'those whose progress notes were saved at the hospital level, and does not list mothers admitted '
                      'to Maternity.'))

# ----------------------------------------------------------------------------------------------------------
# What's new
# ----------------------------------------------------------------------------------------------------------
clone_row_after('>' + KEEP + '<', 'Ward patient list follows admissions (2.7.5)',
                'A patient is listed in the ward they were admitted or transferred into, as in the OpenMRS 3 ward '
                'app, even when their progress notes or prescriptions are saved at another location. Each patient is '
                'in one ward only; patients without a ward admission are listed where they were last seen. Two new '
                'settings choose the admission and discharge encounter types. See section 4.')
clone_row_after('>Ward patient list follows admissions (2.7.5)<', 'Laboratory report 10: results entered (2.7.5)',
                'Workload per lab staff now has one number per person: the results they entered. Every result counts '
                'once, for the person who typed it, so the rows add up to the total. Busiest first.')

open(path, 'w', encoding='utf-8').write(doc)

for name in ['/word/footer1.xml', '/docProps/core.xml', '/docProps/app.xml']:
    p = SRC + name
    try:
        content = open(p, encoding='utf-8').read()
    except FileNotFoundError:
        continue
    open(p, 'w', encoding='utf-8').write(content.replace(OLD_VERSION, VERSION))
print('ok')
