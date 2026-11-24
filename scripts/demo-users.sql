-- Demo accounts for the Sprint 5-6 demonstration: the second teacher and five students (password Demo12345).
-- Mail is not configured locally, so they cannot register through the API. Safe to run again: an existing email is
-- left as it is. teacher@demo.kz, student@demo.kz and admin@demo.kz already exist with the same password.
--
--   & "C:\Program Files\PostgreSQL\18\bin\psql.exe" -h localhost -U postgres -d doc_assistant_db -f scripts/demo-users.sql

SET client_encoding = 'UTF8';
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (email, full_name, password, role, provider, is_email_verified, email_notifications,
                   email_verification_otp_attempts, reset_otp_attempts, teacher_requested, created_at)
SELECT v.email, v.full_name, crypt('Demo12345', gen_salt('bf', 10)), v.role, 'LOCAL', true, true, 0, 0, false, now()
FROM (VALUES
        ('teacher2@demo.kz', 'Айдын Шокпарбай',      'ROLE_TEACHER'),
        ('student1@demo.kz', 'Алия Нурланова',       'ROLE_STUDENT'),
        ('student2@demo.kz', 'Дмитрий Соколов',      'ROLE_STUDENT'),
        ('student3@demo.kz', 'Ержан Бекмуханов',     'ROLE_STUDENT'),
        ('student4@demo.kz', 'Екатерина Иванова',    'ROLE_STUDENT'),
        ('student5@demo.kz', 'Мадина Сатпаева',      'ROLE_STUDENT')
     ) AS v(email, full_name, role)
ON CONFLICT (email) DO NOTHING;

SELECT email, full_name, role FROM users WHERE email LIKE '%@demo.kz' ORDER BY role, email;
