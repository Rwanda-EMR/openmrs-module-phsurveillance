"""Builds the Handover Module User Guide 2.9.0 from the 2.8.2 guide by editing its WordprocessingML in place.

Usage: unzip docs/Handover_Module_User_Guide_2.8.2.docx into a directory, run
    python3 tools/update_user_guide_290.py <directory>
and zip the directory again as docs/Handover_Module_User_Guide_2.9.0.docx.

Documents the changes since 2.8.2: female / male and age-group counts in Answers by test, malaria on the
Laboratory Dashboard counting thick / thin blood smears and reading microscopy answers, and report 14 Patient
lab orders.

Only the Python standard library is used. Paragraphs and table rows are added by cloning an existing paragraph or row
and replacing its text, so the formatting of the guide is kept.
"""
import re
import sys
from xml.sax.saxutils import escape

SRC = sys.argv[1]
OLD_VERSION = '2.8.2'
VERSION = '2.9.0'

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


def rewrite_row(anchor, *cells):
    global doc
    new = row_with(anchor, cells)
    s, e = bounds(anchor, '<w:tr', '</w:tr>')
    doc = doc[:s] + new + doc[e:]


# Paragraph templates, taken before any change.
HEADING2 = para('>Daily Flash Report page<')
BULLET = para('Filter by Date and Shift: Latest of each ward, Day or Night.')
BODY = para('Open Laboratory Handover Report, filter by From, To, shift and status')


def heading(text):
    return set_text(HEADING2, text)


def bullets(*texts):
    return ''.join(set_text(BULLET, t) for t in texts)


def body(*texts):
    return ''.join(set_text(BODY, t) for t in texts)


# ----------------------------------------------------------------------------------------------------------
# Version (what's-new rows keep their own version)
# ----------------------------------------------------------------------------------------------------------
doc = doc.replace('(' + OLD_VERSION + ')', '\0KEEP\0').replace(OLD_VERSION, VERSION).replace('\0KEEP\0',
                                                                                            '(' + OLD_VERSION + ')')

# ----------------------------------------------------------------------------------------------------------
# Section 8: laboratory
# ----------------------------------------------------------------------------------------------------------
insert_after('Laboratory Dashboard: tests requested, answered and pending', bullets(
    'Malaria tested / positive counts every malaria test: the malaria RDT and the microscopy, thick and thin blood '
    'smear (goutte épaisse, frottis mince, blood smear / blood film). A test is a malaria test by its name (malaria, '
    'Plasmodium, goutte épaisse, thick / thin / blood smear or film) or by a parameter named malaria or Plasmodium; '
    'other smears are not counted (Gram, AFB / sputum, Pap, vaginal, peripheral smear for cell morphology). Tests '
    'with other names can be added in the setting patienthandover.lab.malariaConcepts.',
    'A malaria test is positive when an answer, coded or typed, says Positive, names a species (P. falciparum, '
    'vivax, ovale, malariae), a stage (trophozoites, schizonts, gametocytes), gives crosses (+, ++, +++) or a '
    'parasite density above 0. It is negative for Negative, “no parasites seen”, not seen, absent, '
    'none or a density of 0. A patient tested by RDT and by smear counts as two tests. The same reading is used by '
    'reports 4 Positive and 5 Negative, so the dashboard and the reports agree.'))
retext('Laboratory Reports: A. Test status (1 Answered',
       'Laboratory Reports: A. Test status (1 Answered, 2 Unanswered (pending), 3 Cancelled), B. Result outcome (4 '
       'Positive, 5 Negative, 6 Abnormal), C. Volume / workload (7 by test, 8 by ward / service, 9 by lab department, 10 '
       'results entered per lab staff), D. Quality / performance (11 Turnaround time, 12 Delayed results), E. Test '
       'answers (13 Answers by test) and F. Patient (14 Patient lab orders). CSV and PDF downloads need Patient '
       'Handover: Export Reports and contain every row; the screen shows the first 1000.')
retext('Answers by test (report 13): without a test',
       'Answers by test (report 13): without a test, it lists the tests answered in the period with the number of '
       'samples, how many from females and from males, and their most frequent answers; choose a test (for example '
       'the stool exam or the thick blood smear) from the Test list or the table. It then shows how many samples got '
       'each answer for each parameter, and below one row per sample with one column per parameter. Click an answer '
       '(for example Ascaris) to see only those patients, or type in Find in these rows. Answers are cleaned: coded '
       'answers by name; typed answers with spaces, letter case and short forms of negative / positive made the same '
       '(neg, -ve, Négatif become Negative); numbers with their unit and Low / High against the normal range. When a '
       'result was corrected, the latest value is shown. The CSV and PDF contain the answer counts and the samples.')
insert_after('Answers by test (report 13): without a test', bullets(
    'Sex and age of each answer: next to each answer the table shows how many samples came from Female and Male '
    'patients and from each age group, Under 5 y, 5-14 y, 15-49 y and 50 y +. The last row, ALL SAMPLES TESTED, '
    'gives the same counts for everyone tested. Sex not recorded and Age not recorded columns appear only when '
    'some patient has no sex or birth date. Each sample row also shows the patient’s Sex and Age. Sex and '
    'age come from the patient record; the age is the age today, in years. Example: Thick blood smear, '
    'P. falciparum: 42 samples, 25 female, 17 male, 12 under 5.',
    'Patient lab orders (report 14): without a patient, it lists the patients with laboratory orders in the period '
    '(tests ordered, with lab code, answered, last ordered); type in Find a patient to search by name or ID. Click a '
    'patient to see their orders as the laboratory order sheet shows them: department, test, ordered on, orderer, '
    'lab code, code giver, coded on, results entered by, results on and result. ↓ PDF downloads that '
    'patient’s lab report (Patient Handover: Export Reports).'))

# ----------------------------------------------------------------------------------------------------------
# Section 9: reports table
# ----------------------------------------------------------------------------------------------------------
rewrite_row('>Laboratory Reports (Laboratory Data)<', 'Laboratory Reports (Laboratory Data)',
            'Today, week, month or From / To, ward; test for Answers by test; patient for Patient lab orders',
            '14 reports: test status, outcomes, volume and workload, TAT and delays, answers by test with sex and age, '
            'patient lab orders', 'CSV and PDF of each report, PDF lab report of one patient')

# ----------------------------------------------------------------------------------------------------------
# Section 10: settings
# ----------------------------------------------------------------------------------------------------------
rewrite_row('>patienthandover.lab.malariaConcepts<', 'patienthandover.lab.malariaConcepts', '(empty)',
            'Extra test concept IDs counted in the dashboard’s malaria positivity. Malaria RDTs and thick / thin '
            'blood smears (goutte épaisse) are found by name anyway.')

# ----------------------------------------------------------------------------------------------------------
# Section 11: verification
# ----------------------------------------------------------------------------------------------------------
insert_after('The Laboratory Data tile appears on the home page for users with Patient Handover: View Reports', bullets(
    'Answers by test for a test shows Female, Male and the age groups for each answer, and an ALL SAMPLES TESTED '
    'row; the sample rows show Sex and Age.',
    'On the Laboratory Dashboard, Malaria tested / positive includes the thick / thin blood smears of the period; a '
    'smear answered “P. falciparum seen” counts as positive and “no parasites seen” as '
    'negative.'))

# ----------------------------------------------------------------------------------------------------------
# What's new
# ----------------------------------------------------------------------------------------------------------
NEW = [
    ('Sex and age in Answers by test (2.9.0)',
     'Answers by test counts each answer by Female / Male and by age group (Under 5, 5-14, 15-49, 50 +), with an '
     'ALL SAMPLES TESTED row, and shows each sample’s sex and age. See section 8.'),
    ('Malaria counts thick / thin blood smears (2.9.0)',
     'The dashboard’s malaria tested / positive now includes microscopy (thick and thin blood smear, goutte '
     'épaisse) besides the RDT, and reads species, stages, crosses and parasite density as positive. See section 8.'),
    ('Patient lab orders (since 2.8.2)',
     'Laboratory report 14 lists the patients with lab orders and shows one patient’s orders as the order '
     'sheet, with a PDF lab report. See section 8.'),
]
anchor = '>Laboratory report 10: results entered (2.7.5)<'
for title, text in NEW:
    clone_row_after(anchor, title, text)
    anchor = '>' + title + '<'

open(path, 'w', encoding='utf-8').write(doc)

for name in ['/word/footer1.xml', '/docProps/core.xml', '/docProps/app.xml']:
    p = SRC + name
    try:
        content = open(p, encoding='utf-8').read()
    except FileNotFoundError:
        continue
    open(p, 'w', encoding='utf-8').write(content.replace(OLD_VERSION, VERSION))
print('ok')
