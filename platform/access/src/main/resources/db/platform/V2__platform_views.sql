-- O nome de quem fez, para o histórico de qualquer contexto, com o aviso de conta já removida.
create view account_display as
select issuer, subject, name, removed_at is not null as removed from account;
