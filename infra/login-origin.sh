#!/bin/sh
# Põe na política da página (nginx.conf) a origem do login, quando ele fica em outro endereço: LOGIN_ORIGIN, sem barra no fim, como
# https://login.exemplo.com. Vazia, a página só fala com o próprio endereço. O valor entra num cabeçalho de segurança e na
# configuração do nginx: o que não for uma origem impede a página de subir. Sem o TLS (http://), só a própria máquina: localhost e
# 127.0.0.1. Depois de conferir, roda o comando recebido.
set -eu
origin=${LOGIN_ORIGIN:-}
label='[a-z0-9]([a-z0-9-]*[a-z0-9])?'
refuse() {
    echo "LOGIN_ORIGIN não é uma origem: use https://endereço ou https://endereço:porta, em minúsculas e sem barra no fim; http:// só com localhost ou 127.0.0.1." >&2
    exit 1
}
if [ -n "$origin" ]; then
    # O grep confere linha a linha: a quebra de linha é recusada antes, com todo caractere que uma origem não tem.
    case $origin in *[!a-z0-9:/.-]*) refuse ;; esac
    printf '%s\n' "$origin" | grep -Eqx "(https://$label(\.$label)*|http://(localhost|127\.0\.0\.1))(:[0-9]{1,5})?" || refuse
fi
export LOGIN_SOURCE="${origin:+ $origin}"
exec "$@"
