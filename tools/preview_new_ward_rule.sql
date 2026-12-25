-- Preview of the NEW handover ward rule (patienthandover 2.x, PatienthandoverServiceImpl.currentPlace),
-- before deploying. Read-only. Workbench: select the database, then Execute all (Ctrl+Shift+Enter).
--
-- Each patient with any encounter in the last 4 days is put in ONE place:
--   * admitted/transferred into a ward (not the hospital parent location) -> that ward
--   * discharged -> nowhere if the latest encounter is the discharge or in the discharge location
--   * otherwise -> where the latest encounter was saved
-- NOTE: "parent location" here = any location that has child locations (e.g. Kaduha HD).

SET @since = DATE_SUB(CURDATE(), INTERVAL 4 DAY);
SET @adm_types = '95,60,153';  -- Admission, admission Clinical and Bill, Transfer
SET @dis_types = '61,47';      -- Discharge Clinical and Bill, In-Patient Discharge encounter
SET @adt_types = CONCAT(@adm_types, ',', @dis_types);

DROP TEMPORARY TABLE IF EXISTS new_rule;
CREATE TEMPORARY TABLE new_rule AS
SELECT x.patient_id, x.encounter_id AS latest_id, x.location_id AS latest_location,
       adt.encounter_id AS adt_id, adt.encounter_type AS adt_type, adt.location_id AS adt_location,
       x.encounter_datetime AS latest_encounter
FROM (
    SELECT e.patient_id, e.encounter_id, e.location_id, e.encounter_datetime,
           (SELECT a.encounter_id FROM encounter a
            JOIN visit v ON v.visit_id = a.visit_id AND v.voided = 0 AND v.date_stopped IS NULL
            WHERE a.patient_id = e.patient_id AND a.voided = 0 AND FIND_IN_SET(a.encounter_type, @adt_types)
            ORDER BY a.encounter_datetime DESC, a.encounter_id DESC LIMIT 1) AS adt_id
    FROM encounter e
    JOIN patient p ON p.patient_id = e.patient_id AND p.voided = 0
    WHERE e.voided = 0 AND e.encounter_datetime >= @since
      AND NOT EXISTS (SELECT 1 FROM encounter n WHERE n.patient_id = e.patient_id AND n.voided = 0
                      AND (n.encounter_datetime > e.encounter_datetime
                           OR (n.encounter_datetime = e.encounter_datetime AND n.encounter_id > e.encounter_id)))
) x
LEFT JOIN encounter adt ON adt.encounter_id = x.adt_id;

DROP TEMPORARY TABLE IF EXISTS parent_locations;
CREATE TEMPORARY TABLE parent_locations AS
SELECT DISTINCT parent_location AS location_id FROM location WHERE retired = 0 AND parent_location IS NOT NULL;

DROP TEMPORARY TABLE IF EXISTS new_place;
CREATE TEMPORARY TABLE new_place AS
SELECT r.*,
       CASE
           WHEN FIND_IN_SET(r.adt_type, @adm_types) AND r.adt_location IS NOT NULL
                AND r.adt_location NOT IN (SELECT location_id FROM parent_locations)
               THEN r.adt_location
           WHEN FIND_IN_SET(r.adt_type, @dis_types) AND r.adt_location IS NOT NULL
                AND (r.adt_id = r.latest_id OR r.adt_location = r.latest_location)
               THEN NULL
           ELSE r.latest_location
       END AS place
FROM new_rule r;

-- 1. How many patients each ward gets with the new rule
SELECT COALESCE(l.name, '(no location)') AS ward, COUNT(*) AS patients
FROM new_place np LEFT JOIN location l ON l.location_id = np.place
WHERE np.place IS NOT NULL
GROUP BY l.name
ORDER BY patients DESC;

-- 2. Patients listed in Neonatology (change the name to check another ward)
SELECT np.patient_id, CONCAT_WS(' ', pn.given_name, pn.family_name) AS patient,
       np.latest_encounter, ll.name AS latest_encounter_location, al.name AS admitted_to
FROM new_place np
JOIN location w ON w.location_id = np.place AND w.name = 'Neonatology Department'
LEFT JOIN location ll ON ll.location_id = np.latest_location
LEFT JOIN location al ON al.location_id = np.adt_location
LEFT JOIN person_name pn ON pn.person_id = np.patient_id AND pn.voided = 0 AND pn.preferred = 1
ORDER BY np.latest_encounter DESC;
