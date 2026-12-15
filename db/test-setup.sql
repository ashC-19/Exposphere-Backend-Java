-- ExpoSphere test database: PostgreSQL 17, port 5433, next to the app database (owner decision 2026-12-16).
-- Run once, as the postgres superuser:
--
--   & "C:\Program Files\PostgreSQL\17\bin\psql.exe" -h localhost -p 5433 -U postgres -f db\test-setup.sql
--
-- psql asks for the postgres password. The tests connect with the same DB_USERNAME / DB_PASSWORD as the app
-- (from .env) to the database "exposphere_test"; Flyway creates the tables on the first test run.
-- If DB_USERNAME is exposphere_app, run afterwards:  ALTER DATABASE exposphere_test OWNER TO exposphere_app;

\set ON_ERROR_STOP on
CREATE DATABASE exposphere_test ENCODING 'UTF8';
\echo 'Done: database "exposphere_test" created on port 5433.'
