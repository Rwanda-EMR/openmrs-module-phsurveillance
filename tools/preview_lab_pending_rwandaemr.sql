-- Lab orders of the last 3 days that have a Lab ID: what is linked to them, old vs new handover rule.
-- Run in MySQL Workbench on the server database.
SET @lab_type = (SELECT order_type_id FROM order_type WHERE uuid = '52a447d3-a64a-11e3-9aeb-50e549534c5e');

-- A. pihapps lab settings on this server
SELECT property, property_value FROM global_property
WHERE property LIKE 'pihapps.labs.%' OR property LIKE 'labworkflowowa.%' OR property LIKE 'laboratorymanagement.orderType%';

-- B. Which concepts are saved against lab orders (order number / lab id rows are NOT results)
SELECT cn.name AS concept, r.concept_id, count(*) AS obs_linked_to_orders
FROM orders o
JOIN obs r ON r.order_id = o.order_id AND r.voided = 0
LEFT JOIN concept_name cn ON cn.concept_id = r.concept_id AND cn.locale = 'en' AND cn.concept_name_type = 'FULLY_SPECIFIED' AND cn.voided = 0
WHERE o.order_type_id = @lab_type AND o.voided = 0 AND o.date_created >= curdate() - INTERVAL 2 DAY
GROUP BY r.concept_id, cn.name ORDER BY 3 DESC LIMIT 30;

-- C. Orders with a Lab ID: old rule vs new rule (new = only real results count, 'did not perform' excluded)
SELECT o.order_id, o.accession_number AS lab_id, o.fulfiller_status, o.date_created,
       (SELECT count(*) FROM obs r WHERE r.order_id = o.order_id AND r.voided = 0) AS obs_linked,
       (SELECT group_concat(DISTINCT r.concept_id) FROM obs r WHERE r.order_id = o.order_id AND r.voided = 0) AS linked_concepts
FROM orders o
WHERE o.order_type_id = @lab_type AND o.voided = 0 AND o.order_action <> 'DISCONTINUE'
  AND o.accession_number IS NOT NULL AND trim(o.accession_number) <> ''
  AND o.date_created >= curdate() - INTERVAL 2 DAY
ORDER BY o.order_id DESC LIMIT 200;
