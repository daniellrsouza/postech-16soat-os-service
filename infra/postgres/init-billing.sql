-- Banco e usuário do billing-service no mesmo Postgres local (D5: database e usuário por serviço).
CREATE USER billing WITH PASSWORD 'billing';
CREATE DATABASE billing OWNER billing;
