#!/bin/sh
# Na criação do banco: a API usa finance_app, que só lê e grava dados, e as migrações usam finance, o dono do esquema.
set -eu
mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" <<SQL
create user 'finance_app'@'%' identified by '$FINANCE_APP_PASSWORD';
grant select, insert, update, delete on \`finance\`.* to 'finance_app'@'%';
SQL
