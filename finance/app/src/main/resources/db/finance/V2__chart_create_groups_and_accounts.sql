-- As tabelas do Plano de contas: os grupos, com a natureza, e as contas em que os títulos se classificam. A chave leva a empresa junto
-- do id: a conta nunca aponta para o grupo de outra empresa.

create table chart_group (
  company_id varchar(64) not null,
  id uuid not null,
  nature enum('revenue', 'expense') not null,
  name varchar(160) not null,
  active boolean not null,
  revision int not null,
  request_id uuid not null,
  primary key (company_id, id),
  -- Rede: o domínio já compara sem caixa nem acento, com a empresa travada.
  unique key uq_chart_group_company_id_nature_name (company_id, nature, name),
  unique key uq_chart_group_company_id_request_id (company_id, request_id),
  constraint fk_chart_group_company_id foreign key (company_id) references company (id),
  constraint ck_chart_group_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table chart_account (
  company_id varchar(64) not null,
  id uuid not null,
  group_id uuid not null,
  code varchar(20) default null,
  name varchar(160) not null,
  active boolean not null,
  revision int not null,
  request_id uuid not null,
  primary key (company_id, id),
  unique key uq_chart_account_company_id_group_id_name (company_id, group_id, name),
  unique key uq_chart_account_company_id_code (company_id, code),
  unique key uq_chart_account_company_id_request_id (company_id, request_id),
  constraint fk_chart_account_group_id foreign key (company_id, group_id) references chart_group (company_id, id),
  constraint ck_chart_account_code check (code is null or code regexp '^[0-9A-Z.-]{1,20}$'),
  constraint ck_chart_account_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
