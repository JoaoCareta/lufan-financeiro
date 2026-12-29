-- Onde as pessoas do cliente são cadastradas: no próprio Financeiro (own) ou no ERP com que ele divide o login (shared).
alter table tenant
  add column people_source varchar(10) not null default 'own',
  add constraint ck_tenant_people_source check (people_source in ('own', 'shared'));
