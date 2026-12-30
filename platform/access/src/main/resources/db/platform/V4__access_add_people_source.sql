-- Onde as pessoas do cliente são cadastradas: no próprio Financeiro (own) ou no ERP com que ele divide o login (shared).
alter table tenant add column people_source enum('own', 'shared') not null default 'own';
