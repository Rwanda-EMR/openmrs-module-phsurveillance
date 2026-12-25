"""Builds the Handover Module User Guide 2.7.4 from the 2.0.0 guide by editing its WordprocessingML in place.

Usage: unzip docs/Handover_Module_User_Guide_2.0.0.docx into a directory, run
    python3 tools/update_user_guide_274.py <directory> [path/to/FlashReportTemplates.java]
and zip the directory again as docs/Handover_Module_User_Guide_2.7.4.docx.

Adds the Daily Hospital Flash Report (section 4, reports, checks, database table, what's new). The fields of each
service are read from FlashReportTemplates.java so the guide lists exactly what the module shows.

Only the Python standard library is used. Paragraphs and table rows are added by cloning an existing paragraph or row
and replacing its text, so the formatting of the guide is kept.
"""
import os
import re
import sys
from xml.sax.saxutils import escape

SRC = sys.argv[1]
TEMPLATES = sys.argv[2] if len(sys.argv) > 2 else os.path.join(
    os.path.dirname(os.path.abspath(__file__)), '..', 'api', 'src', 'main', 'java', 'org', 'openmrs', 'module',
    'patienthandover', 'flash', 'FlashReportTemplates.java')
OLD_VERSION = '2.0.0'
VERSION = '2.7.4'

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
    """Inserts xml right after the paragraph containing anchor; returns nothing."""
    global doc
    s, e = bounds(anchor, '<w:p', '</w:p>')
    doc = doc[:e] + xml + doc[e:]


def retext(anchor, text):
    global doc
    s, e = bounds(anchor, '<w:p', '</w:p>')
    doc = doc[:s] + set_text(doc[s:e], text) + doc[e:]


def row_with(anchor, cells):
    """A copy of the table row containing anchor with one text per cell."""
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


def clone_row_before(anchor, *cells):
    global doc
    new = row_with(anchor, cells)
    s, e = bounds(anchor, '<w:tr', '</w:tr>')
    doc = doc[:s] + new + doc[s:]


# ----------------------------------------------------------------------------------------------------------
# Flash report fields, from the module source
# ----------------------------------------------------------------------------------------------------------
java = open(TEMPLATES, encoding='utf-8').read()
java = java[java.index('SERVICES = '):java.index('private FlashReportTemplates()')]
services = []
for block in re.split(r'new Service\(', java)[1:]:
    head = re.match(r'\s*"(\w+)",\s*"([^"]+)"', block)
    fields = re.findall(r'\b[nt]\(\s*"([^"]+)",\s*"([^"]+)"\)', block)
    services.append((head.group(2), [label for _, label in fields]))
if not services or not any(name == 'Maternity' and 'Pathology' in f for name, f in services):
    raise SystemExit('could not read the Maternity fields (with Pathology) from %s' % TEMPLATES)

# ----------------------------------------------------------------------------------------------------------
# Version
# ----------------------------------------------------------------------------------------------------------
doc = doc.replace(OLD_VERSION, VERSION)

# ----------------------------------------------------------------------------------------------------------
# Section 4: ward flash report, after "Receive and manage"
# ----------------------------------------------------------------------------------------------------------
HEADING = para('>Receive and manage<')
BULLET = para('The Age column uses hours below 24 hours')

flash_bullets = [
    'Every ward reports its daily counts for each shift. On Make Patient Handover, the Flash report strip above the '
    'worklist shows the values already saved for the current shift and how many are filled (for example 12/19 filled). '
    'Choose Fill flash report, or Edit flash report once values exist.',
    'In the panel choose the Date, the Shift and the Service of the ward. The day shift runs from 07:00 to 18:59 and the '
    'night shift from 19:00 to 06:59; between 00:00 and 06:59 the night shift still belongs to the previous day’s date. '
    'The service is preselected from the ward’s last report, or guessed from the location name (for example a location '
    'named Maternity Ward selects Maternity).',
    'Type the counts. Every value is typed by the ward; nothing is filled in from patient records. Count fields accept '
    'whole numbers only (0 or more); any other text is refused with a message naming the field. Leave a field empty when '
    'the value is not known: it is shown as __ in the report.',
    'Choose Save flash report. A ward has one report per date and shift: saving again updates it, and the panel shows '
    'when it was last saved and by whom.',
    'Values typed but not yet saved when the patient handover is submitted are saved with the handover, and the ward’s '
    'report is attached to it. If a value is invalid the handover is still saved and a warning asks you to save the '
    'flash report again. Patient Saved Handovers shows Attached in the Flash report column, and the handover PDF '
    'includes a WARD FLASH REPORT table.',
    'Fields of each service:',
] + ['%s: %s.' % (name, ', '.join(fields)) for name, fields in services]

page_bullets = [
    'Open the Daily Flash Report tab in the handover menu (privilege Patient Handover: View). It shows the reports of '
    'the login location and its sub-locations. Users with Patient Handover: View Reports can choose Show: Whole hospital '
    'to see every ward.',
    'Filter by Date and Shift: Latest of each ward, Day or Night.',
    'Each ward is a card showing its service, shift, how many fields are filled, when and by whom it was saved, and '
    'whether the shift’s handover has been submitted. Open a card to see all values; its Copy button copies that ward’s '
    'report.',
    'Copy report (or Copy whole hospital report) copies the text in the shared WhatsApp format, ready to paste. Open '
    'Preview the text that will be copied to check it first. For the whole hospital, services that no ward reported are '
    'listed as Not submitted.',
]

new_xml = set_text(HEADING, 'Ward flash report')
new_xml += ''.join(set_text(BULLET, b) for b in flash_bullets)
new_xml += set_text(HEADING, 'Daily Flash Report page')
new_xml += ''.join(set_text(BULLET, b) for b in page_bullets)
insert_after('The Age column uses hours below 24 hours', new_xml)

# ----------------------------------------------------------------------------------------------------------
# Section 9: reports
# ----------------------------------------------------------------------------------------------------------
clone_row_after('>Trolley Report<', 'Daily Flash Report', 'Date, shift, my ward or whole hospital',
                'Values of each ward by service, filled count, saved by, handover submitted, services not submitted',
                'Copy text (one ward or whole hospital)')

# ----------------------------------------------------------------------------------------------------------
# Section 11: verification
# ----------------------------------------------------------------------------------------------------------
insert_after('Patient, pharmacy, trolley, and equipment reports filter correctly',
             set_text(BULLET, 'On Make Patient Handover at a maternity ward, Fill flash report shows the Maternity '
                              'fields including Pathology; a whole number saves and a word is refused. The saved values '
                              'appear on the Daily Flash Report page and in the copied text.'))

# ----------------------------------------------------------------------------------------------------------
# Appendix A: database table
# ----------------------------------------------------------------------------------------------------------
clone_row_after('>laboratory_handover_item<', 'Flash report', 'handover_flash_report',
                'Daily flash report of one ward for one date and shift',
                'flash_report_id; location_id; report_date; shift; service; report_values (field key and value pairs); '
                'batch_uuid of the attached patient handover; audit and void fields; uuid. New fields such as Pathology '
                'need no database change.')
s = find_once('creates or manages the following 19 tables')
doc = doc.replace('creates or manages the following 19 tables', 'creates or manages the following 20 tables')

# ----------------------------------------------------------------------------------------------------------
# What's new
# ----------------------------------------------------------------------------------------------------------
retext('What’s new in version 1.5', '13 What’s new since version 1.2.6')
clone_row_before('>Drafts in the browser tab<', 'Daily flash report (2.7)',
                 'Each ward fills its daily counts per shift from Make Patient Handover; the Daily Flash Report page '
                 'shows them by ward or for the whole hospital and copies them as one shared text. See section 4.')
clone_row_after('>Daily flash report (2.7)<', 'Pathology in the Maternity flash report (2.7.4)',
                'Maternity reports a Pathology count, between Surgical site infection and Critical cases. Whole '
                'numbers only.')

open(path, 'w', encoding='utf-8').write(doc)

for name in ['/word/footer1.xml', '/docProps/core.xml', '/docProps/app.xml']:
    p = SRC + name
    try:
        content = open(p, encoding='utf-8').read()
    except FileNotFoundError:
        continue
    open(p, 'w', encoding='utf-8').write(content.replace(OLD_VERSION, VERSION))
print('ok')
