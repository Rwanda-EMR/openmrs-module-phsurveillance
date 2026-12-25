-- Compare the O3 ward app (/spa/home/ward) with the handover worklist, for ALL wards.
-- For every patient the ward app shows, says whether the handover list shows them too.
--
-- Ward app rule (emrapi inpatient_admissions.hql): open visit + latest admission/transfer/discharge
--   encounter of that visit is an admission or transfer; the ward is that encounter's location.
-- Handover rule (PatienthandoverDao.getActivePatientIdsWithRecentEncounters): the patient's latest
--   encounter of ANY type is at the ward (or a child location) and is within the last 4 days.
--
-- Usage, mysql client:  USE <db>;  SOURCE /path/to/compare_ward_vs_handover.sql
-- Usage, MySQL Workbench: File > Open SQL Script, double-click the database in the left panel
--   (or uncomment the USE line below), then "Execute all" (lightning bolt / Ctrl+Shift+Enter).
--   Each SELECT opens its own result tab. Read-only: nothing is changed in the database.

-- USE openmrs;

SET @since = DATE_SUB(CURDATE(), INTERVAL 4 DAY);  -- handover default "recent days" = 4
-- Encounter types (ids from encounter_type on this server; the emr.* settings are missing here).
--   Admission  95 "Admission"                    60 "admission Clinical and Bill"
--   Transfer  153 "Transfer"
--   Discharge  61 "Discharge Clinical and Bill"  47 "In-Patient Discharge encounter"
-- Change the lists if the ward app is configured with other types.
SET @adm_types = '95,60';
SET @tr_types  = '153';
SET @dis_types = '61,47';
SET @adt_types = CONCAT(@adm_types, ',', @tr_types, ',', @dis_types);

DROP TEMPORARY TABLE IF EXISTS ward_compare;
CREATE TEMPORARY TABLE ward_compare AS
SELECT
    a.location_id                                           AS ward_id,
    COALESCE(w.name, '(no location)')                       AS ward,
    a.patient_id,
    CONCAT_WS(' ', pn.given_name, pn.family_name)          AS patient,
    a.encounter_datetime                                    AS admitted_or_transferred_in,
    le.encounter_datetime                                   AS latest_encounter,
    COALESCE(l.name, '(no location)')                       AS latest_encounter_location,
    et.name                                                 AS latest_encounter_type,
    CASE
        WHEN le.encounter_datetime < @since
            THEN 'MISSING: no encounter in last 4 days'
        WHEN le.location_id IS NULL
          OR (le.location_id <> a.location_id
              AND le.location_id NOT IN (SELECT location_id FROM location WHERE parent_location = a.location_id))
            THEN 'MISSING: latest encounter at another location'
        ELSE 'in both'
    END                                                     AS result
FROM (
    -- latest ADT encounter of each open visit
    SELECT e.*
    FROM encounter e
    JOIN visit v ON v.visit_id = e.visit_id AND v.voided = 0 AND v.date_stopped IS NULL
    WHERE e.voided = 0
      AND FIND_IN_SET(e.encounter_type, @adt_types)
      AND NOT EXISTS (
          SELECT 1 FROM encounter n
          WHERE n.visit_id = e.visit_id AND n.voided = 0 AND FIND_IN_SET(n.encounter_type, @adt_types)
            AND (n.encounter_datetime > e.encounter_datetime
                 OR (n.encounter_datetime = e.encounter_datetime AND n.encounter_id > e.encounter_id)))
) a
JOIN patient p ON p.patient_id = a.patient_id AND p.voided = 0
-- latest encounter of the patient, any type, any location (what the handover list looks at)
JOIN encounter le ON le.patient_id = a.patient_id AND le.voided = 0
 AND NOT EXISTS (
     SELECT 1 FROM encounter n2
     WHERE n2.patient_id = le.patient_id AND n2.voided = 0
       AND (n2.encounter_datetime > le.encounter_datetime
            OR (n2.encounter_datetime = le.encounter_datetime AND n2.encounter_id > le.encounter_id)))
LEFT JOIN location w        ON w.location_id = a.location_id
LEFT JOIN location l        ON l.location_id = le.location_id
LEFT JOIN encounter_type et ON et.encounter_type_id = le.encounter_type
LEFT JOIN person_name pn    ON pn.person_id = a.patient_id AND pn.voided = 0 AND pn.preferred = 1
WHERE FIND_IN_SET(a.encounter_type, CONCAT(@adm_types, ',', @tr_types));  -- not discharged

-- 1. Summary per ward
SELECT ward,
       COUNT(*)                                                         AS ward_app,
       SUM(result = 'in both')                                          AS handover,
       SUM(result = 'MISSING: no encounter in last 4 days')             AS missing_no_recent_encounter,
       SUM(result = 'MISSING: latest encounter at another location')    AS missing_other_location,
       SUM(admitted_or_transferred_in < DATE_SUB(CURDATE(), INTERVAL 30 DAY)) AS admitted_over_30_days_ago
FROM ward_compare
GROUP BY ward
ORDER BY ward_app DESC;

-- 2. Where the "other location" encounters were recorded (main cause to fix)
SELECT latest_encounter_location, latest_encounter_type, COUNT(*) AS patients
FROM ward_compare
WHERE result = 'MISSING: latest encounter at another location'
GROUP BY latest_encounter_location, latest_encounter_type
ORDER BY patients DESC;

-- 3. Detail: every missing patient
SELECT ward, patient_id, patient, admitted_or_transferred_in, latest_encounter,
       latest_encounter_location, latest_encounter_type, result
FROM ward_compare
WHERE result <> 'in both'
ORDER BY ward, result, admitted_or_transferred_in;
