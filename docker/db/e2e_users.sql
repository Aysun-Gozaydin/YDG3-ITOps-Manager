-- Selenium (E2E) testleri için bilinen kullanıcılar. docker/db/init.sh çalıştırır.
-- Parola hash'i dışarıdan gelir:  psql -v e2e_hash='$2a$10$...' -f e2e_users.sql
-- Hepsi ACTIVE ve must_change_password = false: Selenium parola değiştirme ekranına düşmez.
BEGIN;

INSERT INTO departments (name, description)
VALUES ('E2E Test', 'Selenium test kullanıcılarının departmanı');

INSERT INTO employees (department_id, first_name, last_name, email, job_title, hire_date)
SELECT d.department_id, v.first_name, v.last_name, v.email, v.title, CURRENT_DATE - 30
FROM departments d,
     (VALUES ('E2E', 'Yönetici', 'e2e.admin@itops.local',   'Sistem Yöneticisi'),
             ('E2E', 'Teknik',   'e2e.bt@itops.local',      'BT Uzmanı'),
             ('E2E', 'Çalışan',  'e2e.calisan@itops.local', 'Uzman')) AS v(first_name, last_name, email, title)
WHERE d.name = 'E2E Test';

-- Önce ADMIN (onaylayan yok), sonra onun onayladığı iki hesap.
INSERT INTO users (employee_id, password_hash, role, account_status)
SELECT employee_id, :'e2e_hash', 'ADMIN', 'ACTIVE'
FROM employees WHERE email = 'e2e.admin@itops.local';

INSERT INTO users (employee_id, password_hash, role, account_status, approved_by_id, approved_at)
SELECT e.employee_id, :'e2e_hash', v.role, 'ACTIVE',
       (SELECT u.user_id FROM users u JOIN employees a ON a.employee_id = u.employee_id
         WHERE a.email = 'e2e.admin@itops.local'),
       now()
FROM employees e
JOIN (VALUES ('e2e.bt@itops.local', 'IT_STAFF'),
             ('e2e.calisan@itops.local', 'EMPLOYEE')) AS v(email, role) ON v.email = e.email;

COMMIT;
