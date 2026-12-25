-- Why is a lab patient missing from "Patients with pending laboratory results"?
-- Run in MySQL Workbench on the server database. Change @ident to the patient's identifier.
SET @ident = 'PUT-PATIENT-ID-HERE';
SET @lab_type = (SELECT property_value FROM global_property
                 WHERE property = 'laboratorymanagement.orderType.labOrderTypeId');

-- A. The lab code table columns (shows where the automatic lab id is stored)
SHOW COLUMNS FROM laboratorymanagement_lab_code_assignment;

-- B. This patient's lab orders of the last 30 days and every condition the handover list checks
SELECT o.order_id,
       o.date_created,
       o.order_type_id, @lab_type AS lab_order_type_setting,
       o.order_action, o.voided,
       o.accession_number                                      AS accession_on_order,
       l.name                                                  AS encounter_location,
       (SELECT count(*) FROM obs r WHERE r.order_id = o.order_id AND r.voided = 0) AS results_entered,
       CASE WHEN o.accession_number IS NULL OR trim(o.accession_number) = ''
            THEN 'MISSING: no accession number on the order' ELSE 'ok' END AS lab_id_check
FROM orders o
JOIN patient_identifier pi ON pi.patient_id = o.patient_id AND pi.voided = 0 AND pi.identifier = @ident
JOIN encounter e ON e.encounter_id = o.encounter_id
JOIN location l ON l.location_id = e.location_id
WHERE o.date_created >= now() - INTERVAL 30 DAY
ORDER BY o.order_id DESC;

-- C. The lab code rows for the same orders (all columns)
SELECT lca.*
FROM laboratorymanagement_lab_code_assignment lca
JOIN orders o ON o.order_id = lca.order_id
JOIN patient_identifier pi ON pi.patient_id = o.patient_id AND pi.voided = 0 AND pi.identifier = @ident
WHERE o.date_created >= now() - INTERVAL 30 DAY
ORDER BY lca.order_id DESC;

-- D. Whole facility, last 3 days: lab orders with no result, split by "has accession number"
SELECT CASE WHEN o.accession_number IS NULL OR trim(o.accession_number) = ''
            THEN 'no accession number (hidden from handover)' ELSE 'has accession number (shown)' END AS kind,
       (SELECT count(*) FROM laboratorymanagement_lab_code_assignment x WHERE x.order_id = o.order_id) > 0 AS has_lab_code_row,
       count(*) AS orders
FROM orders o
WHERE o.order_type_id = @lab_type AND o.voided = 0 AND o.order_action <> 'DISCONTINUE'
  AND o.date_created >= curdate() - INTERVAL 2 DAY
  AND NOT EXISTS (SELECT 1 FROM obs r WHERE r.order_id = o.order_id AND r.voided = 0)
GROUP BY 1, 2;
