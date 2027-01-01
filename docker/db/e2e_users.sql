-- Selenium (E2E) testlerinin ve AI ajanının (6b) kullandığı hesaplar. docker/db/init.sh, 06_sample_data.sql'den sonra çalıştırır.
-- Parola hash'i dışarıdan gelir:  psql -v e2e_hash='$2a$10$...' -f e2e_users.sql
-- Hepsi ACTIVE ve must_change_password = false: Selenium parola değiştirme ekranına düşmez.
BEGIN;

-- 06_sample_data.sql'deki departmanlara bağlanırlar.
INSERT INTO employees (department_id, first_name, last_name, email, phone, job_title, hire_date)
SELECT d.department_id, v.first_name, v.last_name, v.email, v.phone, v.title, CURRENT_DATE - v.days
FROM (VALUES ('Bilgi Teknolojileri', 'Serkan', 'Aydemir', 'serkan.aydemir@itops.local', '0532 000 00 11', 'BT Müdür Yardımcısı', 1650),
             ('Bilgi Teknolojileri', 'Derya',  'Koçak',   'derya.kocak@itops.local',    '0532 000 00 12', 'BT Uzmanı',           820),
             ('Satış',               'Emre',   'Yalçın',  'emre.yalcin@itops.local',    '0532 000 00 13', 'Satış Temsilcisi',    410)
     ) AS v(dept, first_name, last_name, email, phone, title, days)
JOIN departments d ON d.name = v.dept;

-- Önce ADMIN (onaylayan yok), sonra onun onayladığı iki hesap.
INSERT INTO users (employee_id, password_hash, role, account_status)
SELECT employee_id, :'e2e_hash', 'ADMIN', 'ACTIVE'
FROM employees WHERE email = 'serkan.aydemir@itops.local';

INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at)
SELECT e.employee_id, :'e2e_hash', v.role, 'ACTIVE',
       (SELECT u.user_id FROM users u JOIN employees a ON a.employee_id = u.employee_id
         WHERE a.email = 'serkan.aydemir@itops.local'),
       now()
FROM employees e
JOIN (VALUES ('derya.kocak@itops.local', 'IT_STAFF'),
             ('emre.yalcin@itops.local', 'EMPLOYEE')) AS v(email, role) ON v.email = e.email;

COMMIT;
