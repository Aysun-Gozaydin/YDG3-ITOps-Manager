-- Canlı ortamın tek başlangıç hesabı. docker/canli/init.sh çalıştırır:  psql -v admin_hash='$2a$10$...' -f ilk_yonetici.sql
-- must_change_password = true: geçici parolayla yalnızca parola değiştirme ekranı kullanılabilir.
BEGIN;

INSERT INTO departments (name, description)
VALUES ('Bilgi Teknolojileri', 'BT altyapı ve destek');

INSERT INTO employees (department_id, first_name, last_name, email, job_title, hire_date)
SELECT department_id, 'Sistem', 'Yöneticisi', 'admin@itops.local', 'Sistem Yöneticisi', CURRENT_DATE
FROM departments WHERE name = 'Bilgi Teknolojileri';

INSERT INTO users (employee_id, password_hash, role, account_status, must_change_password)
SELECT employee_id, :'admin_hash', 'ADMIN', 'ACTIVE', true
FROM employees WHERE email = 'admin@itops.local';

COMMIT;
