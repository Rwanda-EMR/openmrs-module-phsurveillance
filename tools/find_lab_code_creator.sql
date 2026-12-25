-- Where is the user / time of a lab code recorded? Searches every likely record for one order.
-- Run in MySQL Workbench on the test server. Change @order_id (an order with a lab code).
SET @order_id = 1553368;
SET @code = (SELECT accession_number FROM orders WHERE order_id = @order_id);
SET @patient = (SELECT patient_id FROM orders WHERE order_id = @order_id);
SET @ordered = (SELECT date_activated FROM orders WHERE order_id = @order_id);

-- 1. Laboratory Management lab code table: how many rows and since when (rows may start after a date)
SELECT COUNT(*) AS lab_code_rows, MIN(assigned_on) AS first_assigned, MAX(assigned_on) AS last_assigned
FROM laboratorymanagement_lab_code_assignment;

-- 2. The order row itself (all columns: look for changed_by / date_changed or similar)
SELECT * FROM orders WHERE order_id = @order_id;

-- 3. Any obs holding the lab code as text (any concept), with who saved it and when
SELECT o.obs_id, o.concept_id,
       (SELECT cn.name FROM concept_name cn WHERE cn.concept_id = o.concept_id AND cn.voided = 0 LIMIT 1) AS concept,
       o.value_text, o.encounter_id, o.order_id, o.creator,
       (SELECT u.username FROM users u WHERE u.user_id = o.creator) AS creator_user, o.date_created, o.voided
FROM obs o
WHERE o.person_id = @patient AND o.value_text = @code;

-- 4. Every column in the database whose name looks like a lab code / accession / sample code
SELECT table_name, column_name
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND (column_name LIKE '%lab_code%' OR column_name LIKE '%labcode%' OR column_name LIKE '%accession%'
       OR column_name LIKE '%sample_code%' OR column_name LIKE '%sample_id%')
ORDER BY table_name;

-- 5. Audit / log tables that may record the change
SELECT table_name, table_rows
FROM information_schema.tables
WHERE table_schema = DATABASE() AND (table_name LIKE '%audit%' OR table_name LIKE '%log%' OR table_name LIKE '%trac_sample%');

-- 6. The patient's encounters from the order day to 3 days after (a lab encounter made when coding?)
SELECT e.encounter_id, et.name AS encounter_type, l.name AS location, e.encounter_datetime, e.creator,
       (SELECT u.username FROM users u WHERE u.user_id = e.creator) AS creator_user, e.date_created,
       e.changed_by, e.date_changed
FROM encounter e
JOIN encounter_type et ON et.encounter_type_id = e.encounter_type
LEFT JOIN location l ON l.location_id = e.location_id
WHERE e.patient_id = @patient AND e.voided = 0
  AND e.encounter_datetime BETWEEN DATE(@ordered) AND DATE(@ordered) + INTERVAL 3 DAY
ORDER BY e.encounter_datetime;

-- 7. Who saved the results of this order and when (lab staff; often the one who coded)
SELECT o.order_id, MIN(r.date_created) AS first_result_saved, MAX(r.date_created) AS last_result_saved,
       GROUP_CONCAT(DISTINCT (SELECT u.username FROM users u WHERE u.user_id = r.creator)) AS result_creators
FROM orders o JOIN obs r ON r.order_id = o.order_id AND r.voided = 0
WHERE o.order_id = @order_id
GROUP BY o.order_id;
