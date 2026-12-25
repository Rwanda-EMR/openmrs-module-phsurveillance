-- Why does compare_ward_vs_handover.sql find no admitted patients? Read-only.
-- Workbench: select the database, then Execute all (Ctrl+Shift+Enter). One result tab per query.

-- A. The emrapi settings the ward app uses (value should be an encounter type uuid)
SELECT property, property_value
FROM global_property
WHERE property IN ('emr.admissionEncounterType', 'emr.transferWithinHospitalEncounterType',
                   'emr.exitFromInpatientEncounterType', 'emrapi.admissionEncounterType')
   OR property LIKE '%dmission%' OR property LIKE '%ransfer%' OR property LIKE '%xitFromInpatient%';

-- B. Encounter types that look like admission / transfer / discharge
SELECT encounter_type_id, name, uuid, retired
FROM encounter_type
WHERE name LIKE '%dmi%' OR name LIKE '%ransf%' OR name LIKE '%ischarg%' OR name LIKE '%xit%'
ORDER BY name;

-- C. Which encounter types are used in OPEN visits right now (top 30)
SELECT et.encounter_type_id, et.name, COUNT(*) AS encounters, COUNT(DISTINCT e.patient_id) AS patients
FROM encounter e
JOIN visit v ON v.visit_id = e.visit_id AND v.voided = 0 AND v.date_stopped IS NULL
JOIN encounter_type et ON et.encounter_type_id = e.encounter_type
WHERE e.voided = 0
GROUP BY et.encounter_type_id, et.name
ORDER BY encounters DESC
LIMIT 30;

-- D. How many open visits there are
SELECT COUNT(*) AS open_visits, COUNT(DISTINCT patient_id) AS patients FROM visit
WHERE voided = 0 AND date_stopped IS NULL;
