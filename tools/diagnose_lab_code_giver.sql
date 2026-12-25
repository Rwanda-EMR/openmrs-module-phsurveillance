-- Why are "Code giver" and "Coded on" empty in the patient lab orders report?
-- Run in MySQL Workbench on the server database. Change @ident to the patient's identifier.
SET @ident = '29600E97M-Y';

-- A. Does the Laboratory Management lab code table exist, and how many rows does it have?
SELECT table_name, table_rows
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name = 'laboratorymanagement_lab_code_assignment';

-- B. The patient's lab orders: lab code on the order, the Laboratory Management row (code giver),
--    and the encounters of obs saved against the order (pihapps specimen collection / results).
SELECT o.order_id,
       o.accession_number                                         AS lab_code_on_order,
       o.encounter_id                                             AS order_encounter,
       lca.lab_code                                               AS lm_lab_code,
       lca.assigned_by                                            AS lm_code_giver_user_id,
       (SELECT u.username FROM users u WHERE u.user_id = lca.assigned_by) AS lm_code_giver,
       lca.assigned_on                                            AS lm_coded_on,
       (SELECT GROUP_CONCAT(DISTINCT CONCAT(ob.encounter_id, IF(ob.encounter_id = o.encounter_id, ' (order encounter)', ''))
               SEPARATOR ', ')
        FROM obs ob WHERE ob.order_id = o.order_id AND ob.voided = 0) AS encounters_of_linked_obs
FROM orders o
JOIN patient_identifier pi ON pi.patient_id = o.patient_id AND pi.voided = 0 AND pi.identifier = @ident
LEFT JOIN laboratorymanagement_lab_code_assignment lca ON lca.order_id = o.order_id
WHERE o.date_activated >= '2026-11-01' AND o.order_action <> 'DISCONTINUE'
ORDER BY o.order_id;

-- C. Whole facility since 2026-11-01: lab-coded orders with / without a Laboratory Management row
SELECT (lca.order_id IS NOT NULL) AS has_lab_code_row, COUNT(*) AS orders_with_accession_number,
       MIN(o.date_activated) AS first_ordered, MAX(o.date_activated) AS last_ordered
FROM orders o
LEFT JOIN laboratorymanagement_lab_code_assignment lca ON lca.order_id = o.order_id
WHERE o.voided = 0 AND o.order_action <> 'DISCONTINUE' AND o.date_activated >= '2026-11-01'
  AND o.accession_number IS NOT NULL AND TRIM(o.accession_number) <> ''
GROUP BY 1;

-- D. Columns of the table, in case the installed version differs
SHOW COLUMNS FROM laboratorymanagement_lab_code_assignment;
