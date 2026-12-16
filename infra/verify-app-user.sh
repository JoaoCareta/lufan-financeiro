#!/bin/sh
# Na verificação, a API usa finance_app (só dados) e as migrações usam finance, o dono do esquema.
set -eu
mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" <<SQL
create user 'finance_app'@'%' identified by '$FINANCE_APP_PASSWORD';
grant select, insert, update, delete, create temporary tables, lock tables, execute on \`finance\`.* to 'finance_app'@'%';
SQL
