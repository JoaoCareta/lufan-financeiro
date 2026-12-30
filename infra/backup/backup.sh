#!/bin/bash
# Cópia diária do banco do Financeiro, na própria conta da hospedagem. Ver "Backup diário" em docs/deploy.md. O banco do login é do ERP,
# que já o copia. O nome do banco sai do endereço que a API usa: uma troca de banco não deixa o backup para trás.
set -uo pipefail
umask 077
folder=$HOME/.local/share/lufan-financeiro/backup
mkdir -p "$folder" && cd "$folder" || exit 1
# A conta não lê o journal: o motivo da última falha fica aqui, e o arquivo vazio diz que deu certo.
exec 2> ultimo-erro.log

url=${DB_URL%%\?*}
part=./financeiro.part
# Com a conta das migrações, que tem o privilégio TRIGGER: a cópia sem os gatilhos não serviria para restaurar, e o dump para no primeiro.
# As cópias de mais de 30 dias só saem depois de uma nova que terminou, e só as daqui, pelo nome.
MYSQL_PWD=$DB_MIGRATE_PASSWORD mariadb-dump --single-transaction --quick --skip-lock-tables --hex-blob --routines --triggers \
    --host=127.0.0.1 --user="$DB_MIGRATE_USER" "${url##*/}" | gzip > "$part" \
  && gunzip -c "$part" | tail -1 | grep 'Dump completed' > /dev/null \
  && mv "$part" "./financeiro-$(date +%F).sql.gz" \
  && find . -maxdepth 1 -type f -name 'financeiro-[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9].sql.gz' -mtime +29 -delete \
  && exit 0
rm -f "$part"
echo "O backup falhou; as cópias anteriores continuam na pasta." >&2
exit 1
