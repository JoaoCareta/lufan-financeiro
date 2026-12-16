"""Retrato de um banco MariaDB e a comparação de dois retratos, para o ensaio de atualização (upgrade.ps1) e o de restauração
(frontend/operations).

O retrato do esquema cobre tabelas e suas opções, colunas na ordem (tipo, nulo, padrão, collation, expressão gerada), índices, FKs,
checks, visões e gatilhos. Ele ignora o que muda de um ambiente para outro sem mudar o comportamento: o DEFINER, a collation
do banco no momento em que cada gatilho foi criado, o nome do banco dentro das visões e os históricos do Flyway. Com `--data`,
entram a contagem e a soma de verificação das linhas de cada tabela, os históricos inclusive; a soma só se compara na mesma versão
do MariaDB.
"""
import argparse
import json
import os
import re
import sys

NAME = re.compile(r"[\w.-]{1,64}", re.ASCII)
HISTORY = re.compile(r"^flyway_(schema_history|history_\w+)$")


def is_history(table):
    return HISTORY.match(table) is not None


def rows(cursor, sql):
    cursor.execute(sql)
    return cursor.fetchall()


def normalize(text, database):
    """Tira o nome do banco e o espaço que o servidor guarda como o texto foi escrito."""
    text = text.replace(f"`{database}`.", "")
    return re.sub(r"\s+", " ", text).strip()


def constraints(cursor, tables, database):
    """FKs (colunas, referência e regras) e checks das tabelas do retrato."""
    for name, table, column, ref_table, ref_column in rows(
            cursor, "select constraint_name, table_name, column_name, referenced_table_name, referenced_column_name "
                    "from information_schema.key_column_usage where table_schema=database() and referenced_table_name is not null "
                    "order by table_name, constraint_name, ordinal_position"):
        if table in tables:
            fk = tables[table]["foreign_keys"].setdefault(name, {"columns": [], "references": ref_table, "referenced": []})
            fk["columns"].append(column)
            fk["referenced"].append(ref_column)
    for name, table, update_rule, delete_rule in rows(
            cursor, "select constraint_name, table_name, update_rule, delete_rule from information_schema.referential_constraints "
                    "where constraint_schema=database()"):
        if table in tables:
            tables[table]["foreign_keys"][name].update(on_update=update_rule, on_delete=delete_rule)
    for table, name, clause in rows(
            cursor, "select table_name, constraint_name, check_clause from information_schema.check_constraints "
                    "where constraint_schema=database()"):
        if table in tables:
            tables[table]["checks"][name] = normalize(clause, database)


def schema_snapshot(cursor):
    (database,) = rows(cursor, "select database()")[0]
    snapshot = {"tables": {}, "views": {}, "triggers": {}}
    for table, engine, collation, row_format, comment in rows(
            cursor, "select table_name, engine, table_collation, row_format, table_comment from information_schema.tables "
                    "where table_schema=database() and table_type='BASE TABLE'"):
        if not is_history(table):
            snapshot["tables"][table] = {"engine": engine, "collation": collation, "row_format": row_format,
                                         "comment": comment, "columns": [], "indexes": {}, "foreign_keys": {}, "checks": {}}
    tables = snapshot["tables"]
    for table, *column in rows(
            cursor, "select table_name, column_name, column_type, is_nullable, column_default, collation_name, extra, "
                    "generation_expression, column_comment from information_schema.columns where table_schema=database() "
                    "order by table_name, ordinal_position"):
        if table in tables:
            tables[table]["columns"].append(column)
    for table, index, seq, column, non_unique, sub_part, kind in rows(
            cursor, "select table_name, index_name, seq_in_index, column_name, non_unique, sub_part, index_type "
                    "from information_schema.statistics where table_schema=database() order by table_name, index_name, seq_in_index"):
        if table in tables:
            tables[table]["indexes"].setdefault(index, []).append([seq, column, non_unique, sub_part, kind])
    constraints(cursor, tables, database)
    for name, definition, security, check_option in rows(
            cursor, "select table_name, view_definition, security_type, check_option from information_schema.views "
                    "where table_schema=database()"):
        snapshot["views"][name] = {"definition": normalize(definition, database), "security": security,
                                   "check_option": check_option}
    for name, table, timing, event, order, statement in rows(
            cursor, "select trigger_name, event_object_table, action_timing, event_manipulation, action_order, action_statement "
                    "from information_schema.triggers where trigger_schema=database()"):
        snapshot["triggers"][name] = {"table": table, "timing": timing, "event": event, "order": order,
                                      "statement": normalize(statement, database)}
    snapshot["routines"] = rows(cursor, "select count(*) from information_schema.routines where routine_schema=database()")[0][0]
    snapshot["events"] = rows(cursor, "select count(*) from information_schema.events where event_schema=database()")[0][0]
    return snapshot


def data_snapshot(cursor):
    found = {}
    for (table,) in rows(cursor, "select table_name from information_schema.tables where table_schema=database() "
                                 "and table_type='BASE TABLE'"):
        ((count,),) = rows(cursor, f"select count(*) from `{table}`")
        # O `extended` lê cada linha, e a ordem delas não muda a soma.
        ((_, checksum),) = rows(cursor, f"checksum table `{table}` extended")
        found[table] = {"rows": count, "checksum": checksum}
    return found


def differences(left, right, path=""):
    """Cada caminho em que os dois retratos divergem, com os dois valores."""
    if isinstance(left, dict) and isinstance(right, dict):
        found = []
        for key in sorted(set(left) | set(right), key=str):
            if key not in left or key not in right:
                found.append(f"{path}/{key}: {'só no segundo' if key not in left else 'só no primeiro'}")
            else:
                found += differences(left[key], right[key], f"{path}/{key}")
        return found
    return [] if left == right else [f"{path}: {json.dumps(left, ensure_ascii=False, default=str)} "
                                     f"!= {json.dumps(right, ensure_ascii=False, default=str)}"]


def connect(args):
    host, user, database = args.host, args.user, args.database
    if not (NAME.fullmatch(host) and NAME.fullmatch(user) and NAME.fullmatch(database)):
        raise ValueError("host, conta e banco aceitam só letras, dígitos, ponto, hífen e sublinhado")
    import pymysql
    return pymysql.connect(host=host, port=args.port, user=user, password=os.environ["FINANCE_COMPARE_PASSWORD"],
                           database=database, charset="utf8mb4", autocommit=False)


def snapshot(connection, data=False):
    with connection.cursor() as cursor:
        cursor.execute("set session transaction isolation level repeatable read")
        cursor.execute("start transaction read only")
        try:
            return schema_snapshot(cursor) | ({"data": data_snapshot(cursor)} if data else {})
        finally:
            connection.rollback()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    commands = parser.add_subparsers(dest="command", required=True)
    take = commands.add_parser("snapshot", help="escreve na saída o retrato de um banco (senha em FINANCE_COMPARE_PASSWORD)")
    take.add_argument("--data", action="store_true", help="inclui a contagem e a soma de verificação das linhas de cada tabela")
    take.add_argument("--host", default="127.0.0.1")
    take.add_argument("--port", type=int, default=3306)
    take.add_argument("--user", required=True)
    take.add_argument("--database", required=True)
    commands.add_parser("diff", help="lê da entrada [retrato1, retrato2] e compara; sai com 1 se divergirem")
    args = parser.parse_args(argv)
    # Sem caminhos na linha de comando: quem chama grava a saída e monta a entrada.
    if args.command == "snapshot":
        with connect(args) as connection:
            json.dump(snapshot(connection, args.data), sys.stdout, indent=1, sort_keys=True, default=str)
        return 0
    left, right = json.load(sys.stdin)
    found = differences(left, right)
    for line in found:
        print(line)
    print(f"{len(found)} diferença(s)")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
