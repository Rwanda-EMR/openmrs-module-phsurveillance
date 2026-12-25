"""Builds the Handover Module User Guide 2.8.2 from the 2.7.5 guide by editing its WordprocessingML in place.

Usage: unzip docs/Handover_Module_User_Guide_2.7.5.docx into a directory, run
    python3 tools/update_user_guide_282.py <directory>
and zip the directory again as docs/Handover_Module_User_Guide_2.8.2.docx.

Documents the changes since 2.7.5: the Maternity units (sub-services) and new terms of the flash report, the
movable flash panel that closes after saving, flash report PDF/CSV downloads, the Flash Report Templates page
(terms, services, units, linked wards), the Laboratory Data home app (dashboard, reports, Answers by test, TAT
and TAT targets), Handover Administration and the new settings and privilege.

Only the Python standard library is used. Paragraphs and table rows are added by cloning an existing paragraph or row
and replacing its text, so the formatting of the guide is kept.
"""
import re
import sys
from xml.sax.saxutils import escape

SRC = sys.argv[1]
OLD_VERSION = '2.7.5'
VERSION = '2.8.2'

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
# Section 2: privileges
# ----------------------------------------------------------------------------------------------------------
rewrite_row('>Open report pages<', 'Patient Handover: View Reports',
            'Open report pages and the Laboratory Data app (dashboard, reports, TAT); see the whole hospital on the '
            'Daily Flash Report page', 'Supervisors, laboratory managers and auditors')
rewrite_row('>Manage catalogues and handovers across permitted location<', 'Patient Handover: Manage',
            'Manage catalogues, handovers across permitted locations and laboratory TAT targets', 'Managers')
clone_row_after('>Select providers beyond the normal restricted list<', 'Patient Handover: Administer',
                'Open Handover Administration and Flash Report Templates: correct, void or restore records, change '
                'module settings, manage flash report terms, services, units and their wards', 'Module administrators')

# ----------------------------------------------------------------------------------------------------------
# Section 4: ward flash report
# ----------------------------------------------------------------------------------------------------------
retext('In the panel choose the Date, the Shift and the Service of the ward.',
       'In the panel choose the Date, the Shift and the Service of the ward. The day shift runs from 07:00 to 18:59 '
       'and the night shift from 19:00 to 06:59; between 00:00 and 06:59 the night shift still belongs to the '
       'previous day’s date. The service is already chosen for you: the service or unit the ward is linked to on '
       'Flash Report Templates (rooms under a linked ward follow it), else the service of the ward’s last '
       'report, else a guess from the location name. You can always choose another one.')
insert_after('In the panel choose the Date, the Shift and the Service of the ward.', bullets(
    'Maternity has its own units in the Service list: Post Partum C/S, Post Partum SVD, Gyneco Hospitalization, '
    'Prenatal, SSI, Private Room, Gyneco OPD, Gyneco Senior OPD, Admission, Labor Ward Waiting, Labor Ward Post Partum '
    'Immediate and Recovery. Each unit has its own form, in the order of its paper form. Maternity (whole service, all '
    'terms) remains for a ward that reports for the whole Maternity.',
    'The panel can be moved: drag it by its title bar so the patient list behind it stays readable. It reopens where '
    'you left it on that computer; double-click the title bar to put it back on the right side.'))
retext('Choose Save flash report. A ward has one report per date and shift',
       'Choose Save flash report. A ward has one report per date and shift: saving again updates it. After a '
       'successful save the panel closes by itself and the Flash report strip turns green for a moment; if the save '
       'fails the panel stays open and shows why.')
retext('Fields of each service:',
       'Fields of each service (the built-in templates; administrators can change them on Flash Report Templates):')
retext('Maternity: Clients, New Admitted, Deliveries (SVD)',
       'Maternity (whole service): Clients, New Admitted, Deliveries (SVD), Deliveries (C/S), Scheduled C/S, IOL, Live '
       'births, Stillbirths, PPH cases, Pre-eclampsia / Eclampsia, Surgical site infection, Pathology, Critical cases, '
       'PPFP, Total Discharged, Referred out, Referred neonates, Counter-referred, Maternal deaths, Scheduled '
       'Laparotomy, Scheduled Myomectomy, Scheduled Aspiration, Scheduled Safe Abortion, Pending on Admission, Active '
       'Phase, Latent Phase, Tocolyse, Incomplete Abortion, Scheduled IOL, Threatened Abortion, Urinary Tract '
       'Infection, PPROM, PROM, Scheduled washout, Scheduled Secondary suture, Scheduled Next Day, PACU, Post-natal '
       'Transfer.')
insert_after('Maternity (whole service): Clients, New Admitted', bullets(
    'Maternity - Post Partum C/S: Clients, New Cases, PPFP, PPH cases, Pre-eclampsia / Eclampsia, Pathology, Critical '
    'cases, Referred neonates, Referred out, Maternal deaths, Total Discharged.',
    'Maternity - Post Partum SVD: Clients, New Cases, PPH cases, PPFP, Pre-eclampsia / Eclampsia, Pathology, Critical '
    'cases, Referred neonates, Referred out, Maternal deaths, Total Discharged.',
    'Maternity - Gyneco Hospitalization: Clients, New Cases, Scheduled Laparotomy, Scheduled Myomectomy, Scheduled '
    'Aspiration, Scheduled Safe Abortion, Incomplete Abortion, Critical cases, PPFP, Maternal deaths, Referred out, '
    'Total Discharged.',
    'Maternity - Prenatal: Clients, New Cases, Scheduled C/S, Scheduled IOL, Pre-eclampsia / Eclampsia, Critical '
    'cases, Threatened Abortion, Urinary Tract Infection, PPROM, PROM, Maternal deaths, Referred out, Total '
    'Discharged.',
    'Maternity - SSI: Clients, New Cases, Scheduled washout, Scheduled Secondary suture, Pre-eclampsia / Eclampsia, '
    'Critical cases, Maternal deaths, Referred out, Total Discharged.',
    'Maternity - Private Room: Clients, New Cases, Critical cases, Scheduled Laparotomy, Scheduled Myomectomy, '
    'Scheduled Aspiration, Scheduled Safe Abortion, Scheduled C/S, Scheduled IOL, Maternal deaths, Referred out, Total '
    'Discharged.',
    'Maternity - Gyneco OPD and Gyneco Senior OPD: New Cases, Scheduled C/S, Scheduled IOL, Scheduled Laparotomy, '
    'Scheduled Myomectomy, Scheduled Aspiration, Scheduled Safe Abortion, Scheduled Next Day, Critical cases, '
    'Pre-eclampsia / Eclampsia, Referred out.',
    'Maternity - Admission: Clients, New cases OPD, Admitted IPD, Critical cases, Pending on Admission, Maternal '
    'deaths, Pre-eclampsia / Eclampsia, PPH cases.',
    'Maternity - Labor Ward Post Partum Immediate: Live births, Stillbirths, PPH cases, Pre-eclampsia / Eclampsia, '
    'Critical cases, PPFP, Referred out, Referred neonates, Maternal deaths, Post-natal Transfer.',
    'Maternity - Recovery: Live births, Stillbirths, PPH cases, Pre-eclampsia / Eclampsia, Pathology, Critical cases, '
    'PPFP, Referred out, Referred neonates, Maternal deaths, PACU.',
    'Maternity - Labor Ward Waiting: New cases, Deliveries (SVD), Referred neonates, Active Phase, Latent Phase, IOL, '
    'Pre-eclampsia / Eclampsia, Tocolyse, Scheduled C/S, Critical cases, Maternal deaths.'))

# Daily Flash Report page
retext('Copy report (or Copy whole hospital report) copies the text',
       'Copy report (or Copy whole hospital report) copies the text in the shared WhatsApp format, ready to paste. '
       'Open Preview the text that will be copied to check it first. Maternity units are printed under one Maternity '
       'heading, each with its own sub-heading. For the whole hospital, services that no ward or unit reported are '
       'listed as Not submitted.')
insert_after('Copy report (or Copy whole hospital report) copies the text', bullets(
    'Download the flash report on its own, without the patient handover: ↓ PDF and ↓ Excel (CSV) export '
    'what the page shows (date, shift, my ward or whole hospital). Each ward’s card has its own ↓ PDF link, '
    'also on the flash report shown with a submitted patient handover. The PDF lists each service with its units, the '
    'ward, who saved it and when, and the services not submitted; the CSV has one row per field (date, shift, service, '
    'unit, ward, field, value, saved, saved by).'))

# Flash Report Templates (administrators)
insert_after('Download the flash report on its own, without the patient handover', heading(
    'Flash Report Templates (administrators)') + body(
    'The hospital keeps one list of terms (each count it collects) and the services and units (sub-services) that '
    'pick terms for their form. Wards only choose their service or unit. Open Administration > Flash Report Templates '
    '(privilege Patient Handover: Administer). Every change is written to the audit log. Until an administrator saves '
    'a change, the built-in templates listed above are used.') + bullets(
    'Services and units: the list shows each service with its units; a red “no ward” tag and a warning '
    'show those not linked to a ward yet. Choose + New service, + Add a unit to …, or a service to edit its name, '
    'the service it belongs to, its words in ward names, its wards and its form fields.',
    'Wards (locations) are required: link every service or unit to at least one ward of the facility (the locations '
    'whose parent is the facility of your login location). A ward reports as one service only: choosing a ward shown '
    'as “now: …” moves it, and the message says so. The linked ward’s flash report opens with '
    'that service already chosen; the nurse can still change it.',
    'Form fields: add a term from the list, or type a new term name and type (number or text) to create it; reorder '
    'with ↑ ↓, remove with ×, and give a field its own wording on this form (for example Children for '
    'Patients in Pediatrics).',
    'Wards tab: every ward of the facility with the service it is assigned to, the service its next report opens '
    'with and why (Assigned, From parent, Last saved report, Guessed from the name, Not set). Use it to assign many '
    'wards at once; a change that would leave a service without a ward is refused.',
    'Terms tab: rename a term or retire it, and add terms. A term’s key is made from its first name and never '
    'changes, so renaming keeps saved values. A retired term disappears from every form; values already saved still '
    'show on old reports, marked “no longer on the form”.',
    'Retire, never delete: a retired service or unit is no longer offered to wards and is not listed as Not '
    'submitted; reports already saved with it still show.',
    'Copy to another hospital: copy the templates as text and paste them on another server under Use templates from '
    'another hospital. Restore the built-in templates goes back to the delivered ones. In both cases this '
    'hospital’s terms and services that are missing are kept as retired, and its ward links are kept.',
    'If someone else saved the templates while your page was open, your save is refused: reload the page and redo '
    'the change.'))

# ----------------------------------------------------------------------------------------------------------
# Section 8: laboratory
# ----------------------------------------------------------------------------------------------------------
retext('The global property laboratorymanagement.orderType.labOrderTypeId must contain the laboratory order type ID',
       'The laboratory order type is read as the RwandaEMR lab workflow reads it: pihapps.labs.labOrderType (UUID, '
       'ID or name), else labworkflowowa.testOrderType, else laboratorymanagement.orderType.labOrderTypeId, else the '
       'Test Order type. It can be set on Handover Administration > Settings.')
insert_after('Open Laboratory Handover Report, filter by From, To, shift and status', heading(
    'Laboratory Data: dashboard, reports and TAT') + body(
    'The Laboratory Data tile on the OpenMRS home page (privilege Patient Handover: View Reports) opens the laboratory '
    'numbers, kept apart from the laboratory handover. They are computed from the orders and results already '
    'recorded in the EMR, for the whole hospital or one ward, for Today, This week, This month or a From / To period '
    '(at most 366 days). Its own menu has Overview, Laboratory Dashboard, Laboratory Reports, Answers by test, '
    'Laboratory TAT and Lab TAT Targets.') + bullets(
    'Laboratory Dashboard: tests requested, answered and pending, average TAT, positive, negative and abnormal '
    'results, critical values and malaria tested / positive, with charts of tests per day, status of requests, '
    'pending tests against their target TAT, most requested tests, tests by ward and by lab department, results '
    'within target TAT and requests by hour of day. Each number opens the matching report.',
    'Laboratory Reports: A. Test status (1 Answered, 2 Unanswered (pending), 3 Cancelled), B. Result outcome (4 '
    'Positive, 5 Negative, 6 Abnormal), C. Volume / workload (7 by test, 8 by ward / service, 9 by lab department, 10 '
    'results entered per lab staff), D. Quality / performance (11 Turnaround time, 12 Delayed results) and E. Test '
    'answers (13 Answers by test). CSV and PDF downloads need Patient Handover: Export Reports and contain every '
    'row; the screen shows the first 1000.',
    'Answers by test (report 13): without a test, it lists the tests answered in the period with their most frequent '
    'answers; choose a test (for example the stool exam) from the Test list or the table. It then shows how many '
    'samples got each answer for each parameter, and below one row per sample with one column per parameter. Click '
    'an answer (for example Ascaris) to see only those patients, or type in Find in these rows. Answers are cleaned: '
    'coded answers by name; typed answers with spaces, letter case and short forms of negative / positive made the '
    'same (neg, -ve, Négatif become Negative); numbers with their unit and Low / High against the normal range. '
    'When a result was corrected, the latest value is shown. The CSV and PDF contain the answer counts and the '
    'samples.',
    'Laboratory TAT (report 11): TAT runs from the lab code (sample received) to the first result. The table per test '
    'shows samples, average wait from order to receipt, average and median TAT and % within target; each test’s '
    'target can be changed there (minutes or hours) with Patient Handover: Manage. Below, every sample with its '
    'times and status.',
    'Lab TAT Targets: the default target and every test’s own target, with search. Tests without their own '
    'target use the default (24 hours unless changed).'))

# ----------------------------------------------------------------------------------------------------------
# Section 9: reports table
# ----------------------------------------------------------------------------------------------------------
rewrite_row('>Values of each ward by service, filled count, saved by, handover submitted, services not submitted<',
            'Daily Flash Report', 'Date, shift, my ward or whole hospital',
            'Values of each ward by service and unit, filled count, saved by, handover submitted, services not '
            'submitted', 'Copy text, PDF and CSV of the view, PDF of one ward')
clone_row_after('>Patients, lab codes, order dates, comments, teams and progress<', 'Laboratory Reports (Laboratory Data)',
                'Today, week, month or From / To, ward; test for Answers by test',
                '13 reports: test status, outcomes, volume and workload, TAT and delays, answers by test',
                'CSV and PDF of each report')

# ----------------------------------------------------------------------------------------------------------
# Section 10: settings and administration
# ----------------------------------------------------------------------------------------------------------
clone_row_after('>patienthandover.ward.dischargeEncounterTypes<', 'patienthandover.flash.templates', '(empty)',
                'Flash report terms, services, units and their linked wards, as JSON written by the Flash Report '
                'Templates page. Empty: the built-in templates. Edit it on that page, not by hand.')
clone_row_after('>patienthandover.flash.templates<', 'patienthandover.lab.tatTargets', 'default=24',
                'Laboratory TAT target in hours: the default and per test (test concept ID = hours), set on the Lab '
                'TAT Targets page.')
clone_row_after('>patienthandover.lab.tatTargets<', 'patienthandover.lab.malariaConcepts', '(empty)',
                'Malaria test concept IDs counted in the dashboard’s malaria positivity (tests named malaria '
                'count anyway).')
clone_row_after('>patienthandover.lab.malariaConcepts<', 'pihapps.labs.labOrderType', '(empty)',
                'Order type of laboratory tests (UUID, ID or name), shared with the RwandaEMR lab workflow. Empty: '
                'labworkflowowa.testOrderType, then laboratorymanagement.orderType.labOrderTypeId, then Test Order.')
insert_after('Do not update status or signature fields directly in SQL.', heading('Handover Administration') + body(
    'Administration > Handover Administration (privilege Patient Handover: Administer) has five tabs. Overview: '
    'counts per handover type and a configuration check with links to fix what is missing. Records: find any handover '
    'or flash report, see it in full, correct it, void or restore it with a reason. Settings: the module’s own '
    'settings grouped by topic. Drafts: unsent Make Patient Handover drafts, which can be cleared. Audit log: every '
    'change, by whom and when. Other administration pages: Flash Report Templates, Lab TAT Targets, Emergency Trolley '
    'Items, Equipment Items, OpenMRS roles and settings.') + heading('Home page tiles') + body(
    'The Patient Handover and Laboratory Data tiles are defined in the Initializer configuration, not in the module. '
    'The Laboratory Data tile is the entry rwandaemr.laboratoryData in '
    'configuration/appframework/imbemr/home_apps_extension.json: type link, label Laboratory Data, url '
    'patienthandover/laboratoryData.page, icon fas fa-fw fa-vials, requiredPrivilege Patient Handover: View Reports, '
    'extensionPointId org.openmrs.referenceapplication.homepageLink. The file is read when OpenMRS starts.'))

# ----------------------------------------------------------------------------------------------------------
# Section 11: verification
# ----------------------------------------------------------------------------------------------------------
retext('On Make Patient Handover at a maternity ward, Fill flash report shows the Maternity fields',
       'On Make Patient Handover at a ward linked to a Maternity unit, Fill flash report opens with that unit and its '
       'fields; a whole number saves and a word is refused. After Save the panel closes; the values appear on the '
       'Daily Flash Report page, in the copied text and in the PDF and CSV downloads.')
insert_after('On Make Patient Handover at a ward linked to a Maternity unit', bullets(
    'The flash panel can be dragged by its title bar and reopens where it was left.',
    'Flash Report Templates opens for an administrator; every service in use is linked to a ward (no warning is '
    'shown), and the Wards tab lists the wards of the facility.',
    'The Laboratory Data tile appears on the home page for users with Patient Handover: View Reports and opens the '
    'dashboard, reports, Answers by test and TAT; choosing a test in Answers by test shows its answer counts.'))

# ----------------------------------------------------------------------------------------------------------
# Appendix A: flash report table
# ----------------------------------------------------------------------------------------------------------
rewrite_row('flash_report_id; location_id; report_date; shift; service',
            'Flash report', 'handover_flash_report', 'Daily flash report of one ward for one date and shift',
            'flash_report_id; location_id; report_date; shift; service (service or unit code, for example '
            'MATERNITY_PP_CS); report_values (field key and value pairs); batch_uuid of the attached patient '
            'handover; audit and void fields; uuid. The templates (terms, services, units, linked wards) are kept in '
            'the setting patienthandover.flash.templates; new terms and units need no database change.')

# ----------------------------------------------------------------------------------------------------------
# What's new
# ----------------------------------------------------------------------------------------------------------
NEW = [
    ('Maternity units and new terms (2.8)',
     'Maternity has 12 units (Post Partum C/S, Prenatal, Labor Ward Waiting, Recovery ...), each with its own flash '
     'report form, printed under one Maternity heading. 19 new Maternity terms such as Scheduled Laparotomy, Active '
     'Phase, PPROM and PACU. See section 4.'),
    ('Flash Report Templates (2.8)',
     'Administrators manage the flash report terms, services and units; wards only choose. Terms and services are '
     'retired, never deleted. Templates can be copied to another hospital. See section 4.'),
    ('Each service linked to its wards (2.8.2)',
     'Every service and unit is linked to the wards of the facility that report as it; their flash report opens with '
     'it already chosen and the nurse can still change it. Wards tab to review and assign. See section 4.'),
    ('Movable flash panel (2.8)',
     'Drag the flash report panel by its title bar; it closes by itself after a successful save.'),
    ('Flash report downloads (2.8)',
     'The Daily Flash Report page downloads the flash report on its own as PDF or CSV, for the view or one ward.'),
    ('Laboratory Data home app (2.8)',
     'Laboratory Dashboard, Laboratory Reports, Laboratory TAT and Lab TAT Targets have their own home page tile and '
     'menu, apart from the laboratory handover. See section 8.'),
    ('Answers by test (2.8)',
     'Laboratory report 13 shows the clean answers of a chosen test (for example the stool exam), counted per answer '
     'and per patient, with a click to keep only one answer. See section 8.'),
    ('Laboratory dashboard, reports and TAT targets (since 2.7.5)',
     'Dashboard with charts, 12 laboratory reports with CSV and PDF, and a TAT target per test. See section 8.'),
    ('Handover Administration (since 2.7.5)',
     'One page for administrators to check the configuration, correct, void or restore records, change settings, '
     'clear drafts and read the audit log. See section 10.'),
]
anchor = '>Laboratory report 10: results entered (' + OLD_VERSION + ')<'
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
