#!/bin/sh
# Only runs when the PostgreSQL data volume is empty. No runtime password reset.
set -eu
psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  --set=ON_ERROR_STOP=1 <<'SQL'
\getenv app_password APP_DB_PASSWORD
CREATE ROLE mmconnect LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'app_password';
ALTER DATABASE mmconnect OWNER TO mmconnect;
GRANT USAGE, CREATE ON SCHEMA public TO mmconnect;
SQL
