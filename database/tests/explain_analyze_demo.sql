-- =====================================================================
-- ITOps Manager | tests/explain_analyze_demo.sql
-- EXPLAIN ANALYZE deneyi: indexin etkisi. Boş şema (01..05) yüklü bir DENEME veritabanında çalıştırın;
-- veriyi kirletir. Toplu giriş için trigger'lar geçici kapatılır (session_replication_role = replica).
-- =====================================================================
\set ON_ERROR_STOP on
SET session_replication_role = replica;
INSERT INTO departments (name) VALUES ('BT');
INSERT INTO employees (department_id, first_name, last_name, email, hire_date)
SELECT 1, 'Ad'||g, 'Soyad'||g, 'kisi'||g||'@x.local', CURRENT_DATE FROM generate_series(1, 2000) g;
INSERT INTO support_tickets (requester_id, ticket_type, title, priority, status, created_at, updated_at, updated_by_id)
SELECT 1 + (g % 2000), 'INCIDENT', 'Talep '||g,
       (ARRAY['LOW','MEDIUM','HIGH','CRITICAL'])[1 + g % 4], 'OPEN',
       now() - (g % 365 || ' days')::interval, now() - (g % 365 || ' days')::interval, 1
FROM generate_series(1, 300000) g;
SET session_replication_role = DEFAULT;
ANALYZE support_tickets;
\echo '--- 1) INDEKSSIZ: bir çalışanın talepleri'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF) SELECT * FROM support_tickets WHERE requester_id = 1234;
CREATE INDEX ix_tickets_requester ON support_tickets (requester_id);
ANALYZE support_tickets;
\echo '--- 2) INDEKSLI: aynı sorgu'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF) SELECT * FROM support_tickets WHERE requester_id = 1234;
\echo '--- 3) INDEKSSIZ: açık + kritik talepler (son 7 gün)'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF) SELECT ticket_id FROM support_tickets WHERE status='OPEN' AND priority='CRITICAL' AND created_at > now() - interval '7 days';
CREATE INDEX ix_tickets_open_priority ON support_tickets (priority, created_at) WHERE status IN ('OPEN','IN_PROGRESS','WAITING');
ANALYZE support_tickets;
\echo '--- 4) INDEKSLI (partial index)'
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF, TIMING OFF) SELECT ticket_id FROM support_tickets WHERE status='OPEN' AND priority='CRITICAL' AND created_at > now() - interval '7 days';
