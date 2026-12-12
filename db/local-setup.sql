-- ExpoSphere local database setup (PostgreSQL 17, port 5433).
-- Creates the application user and database. Run once, as the postgres superuser:
--
--   & "C:\Program Files\PostgreSQL\17\bin\psql.exe" -h localhost -p 5433 -U postgres -f db\local-setup.sql
--
-- psql asks for the postgres password, then for a NEW password for the application user.
-- Put that new password in .env as DB_PASSWORD. No password is stored in this file.

\set ON_ERROR_STOP on
\prompt 'New password for exposphere_app: ' app_password

CREATE ROLE exposphere_app WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'app_password';
CREATE DATABASE exposphere OWNER exposphere_app ENCODING 'UTF8';

\connect exposphere
-- The application user owns its own schema; nobody else gets default access.
REVOKE ALL ON SCHEMA public FROM PUBLIC;
ALTER SCHEMA public OWNER TO exposphere_app;

\echo 'Done: database "exposphere" owned by "exposphere_app" on port 5433.'
