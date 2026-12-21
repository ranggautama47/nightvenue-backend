BEGIN;
INSERT INTO venues (code,name,timezone,business_day_cutoff_hour,opening_hours,is_active,created_at,updated_at)
VALUES ('D8-STAGE1B','D8 Candidate Venue','Asia/Jakarta',6,'{"mon":["18:00","02:00"],"tue":["18:00","02:00"],"wed":["18:00","02:00"],"thu":["18:00","02:00"],"fri":["18:00","03:00"],"sat":["18:00","03:00"],"sun":["18:00","02:00"]}'::jsonb,true,now(),now())
RETURNING id AS venue_id \gset
INSERT INTO venue_tables (venue_id,code,area,minimum_spend,status,is_active,capacity,version) VALUES
(:venue_id,'D8-VIP-0','VIP',0,'AVAILABLE',true,4,0),
(:venue_id,'D8-VIP-1M','VIP',1000000,'AVAILABLE',true,4,0),
(:venue_id,'D8-VIP-3M','VIP',3000000,'AVAILABLE',true,4,0),
(:venue_id,'D8-VIPL-7M','VIP Lounge',7000000,'AVAILABLE',true,4,0),
(:venue_id,'D8-MAIN-0','Main Floor',0,'AVAILABLE',true,4,0),
(:venue_id,'D8-BARSIDE-0','Bar Side',0,'AVAILABLE',true,4,0);
INSERT INTO venue_faqs (venue_id,intent,answer_template,is_active)
VALUES (:venue_id,'BOTTLE_KEEPING','Bottle keeping tersedia untuk produk tertentu.',true);
COMMIT;
SELECT id,code,name,timezone,business_day_cutoff_hour,opening_hours,is_active FROM venues WHERE code='D8-STAGE1B';
SELECT code,area,minimum_spend,status,is_active,capacity FROM venue_tables WHERE venue_id=(SELECT id FROM venues WHERE code='D8-STAGE1B') ORDER BY code;
SELECT intent,answer_template,is_active FROM venue_faqs WHERE venue_id=(SELECT id FROM venues WHERE code='D8-STAGE1B');
SELECT 'venues='||(SELECT count(*) FROM venues WHERE code='D8-STAGE1B')||',tables='||(SELECT count(*) FROM venue_tables WHERE venue_id=(SELECT id FROM venues WHERE code='D8-STAGE1B'))||',faqs='||(SELECT count(*) FROM venue_faqs WHERE venue_id=(SELECT id FROM venues WHERE code='D8-STAGE1B')) AS fixture_counts;
