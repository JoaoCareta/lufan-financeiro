-- As tabelas do Acesso: clientes e empresas, contas, perfis, regras pessoais e histórico.
-- A chave estrangeira leva o grupo ou a empresa junto do id: uma linha nunca aponta para o cadastro de outro cliente.

create table business_group (
  id varchar(64) not null,
  name varchar(128) not null,
  primary key (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

-- O cliente: o grupo com o emissor e as chaves do login dele. Suspenso, ninguém do grupo entra.
create table tenant (
  group_id varchar(64) not null,
  issuer varchar(255) not null,
  jwks_uri varchar(512) not null,
  realm varchar(128) not null,
  web_host varchar(255) default null,
  suspended_at datetime(6) default null,
  primary key (group_id),
  unique key uq_tenant_web_host (web_host),
  -- Não é único: dois grupos podem entrar pelo mesmo realm.
  key ix_tenant_issuer (issuer),
  constraint fk_tenant_group_id foreign key (group_id) references business_group (id),
  -- A coluna é binária: com maiúsculas, a chave única deixaria dois clientes no mesmo endereço.
  constraint ck_tenant_web_host check (web_host = lower(web_host))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table company (
  id varchar(64) not null,
  group_id varchar(64) not null,
  name varchar(128) not null,
  time_zone varchar(64) not null default 'America/Sao_Paulo',
  primary key (id),
  unique key uq_company_group_id_id (group_id, id),
  unique key uq_company_group_id_name (group_id, name),
  constraint fk_company_group_id foreign key (group_id) references business_group (id),
  -- O id vai no endereço das rotas e abre o alvo do histórico ("empresa/pessoa"): sem barra nem espaço.
  constraint ck_company_id check (id regexp '^[a-z0-9-]+$')
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

-- A conta removida fica, para o histórico ter nome, e libera o login e o e-mail para um novo cadastro.
create table account (
  id uuid not null,
  group_id varchar(64) not null,
  issuer varchar(255) not null,
  subject varchar(255) not null,
  name varchar(128) not null,
  directory_login varchar(64) default null,
  email varchar(254) default null,
  removed_at datetime(6) default null,
  primary key (id),
  unique key uq_account_group_id_id (group_id, id),
  unique key uq_account_issuer_subject (issuer, subject),
  unique key uq_account_issuer_directory_login (issuer, directory_login),
  constraint fk_account_group_id foreign key (group_id) references business_group (id),
  constraint ck_account_login check ((directory_login is null) = (removed_at is not null)),
  constraint ck_account_directory_login check (directory_login = lower(directory_login))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table access_profile (
  id uuid not null,
  company_id varchar(64) not null,
  name varchar(128) not null,
  description varchar(255) not null default '',
  revision int not null default 1,
  primary key (id),
  unique key uq_access_profile_company_id_id (company_id, id),
  unique key uq_access_profile_company_id_name (company_id, name),
  constraint fk_access_profile_company_id foreign key (company_id) references company (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

-- O gatilho da V3 preenche a empresa, que é sempre a do perfil.
create table access_profile_right (
  profile_id uuid not null,
  permission_key varchar(80) not null,
  company_id varchar(64) not null,
  primary key (profile_id, permission_key),
  key ix_access_profile_right_company_id_profile_id (company_id, profile_id),
  constraint fk_access_profile_right_profile_id foreign key (company_id, profile_id)
    references access_profile (company_id, id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

-- A pessoa na empresa: sem esta linha, a conta não participa dela.
create table user_policy (
  company_id varchar(64) not null,
  account_id uuid not null,
  group_id varchar(64) not null,
  administrator boolean not null default false,
  profile_id uuid default null,
  revision int not null default 1,
  primary key (company_id, account_id),
  key ix_user_policy_account_id (account_id),
  key ix_user_policy_group_id_company_id (group_id, company_id),
  key ix_user_policy_group_id_account_id (group_id, account_id),
  key ix_user_policy_company_id_profile_id (company_id, profile_id),
  constraint fk_user_policy_company_id foreign key (group_id, company_id) references company (group_id, id),
  constraint fk_user_policy_account_id foreign key (group_id, account_id) references account (group_id, id),
  constraint fk_user_policy_profile_id foreign key (company_id, profile_id) references access_profile (company_id, id),
  constraint ck_user_policy_administrator check (administrator in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table person_rule (
  company_id varchar(64) not null,
  account_id uuid not null,
  permission_key varchar(80) not null,
  decision enum('allow', 'deny') not null,
  primary key (company_id, account_id, permission_key),
  constraint fk_person_rule_account_id foreign key (company_id, account_id)
    references user_policy (company_id, account_id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

-- O histórico não tem chave estrangeira: guarda também a negativa numa empresa que não existe.
create table access_audit (
  id bigint not null auto_increment,
  occurred_at datetime(6) not null default utc_timestamp(6),
  actor varchar(255) not null,
  issuer varchar(255) not null,
  actor_name varchar(128) default null,
  group_id varchar(64) default null,
  company_id varchar(64) default null,
  action varchar(80) not null,
  target text not null,
  result enum('allowed', 'denied') not null,
  reason text not null,
  ip varchar(45) default null,
  occurrences int not null default 1,
  last_at datetime(6) default null,
  correlation uuid not null,
  primary key (id),
  key ix_access_audit_company_id_id (company_id, id),
  key ix_access_audit_group_id_company_id_id (group_id, company_id, id),
  key ix_access_audit_actor_occurred_at (actor, occurred_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

-- O cadastro excluído, como estava. A conta é de todas as empresas do grupo e fica sem empresa.
create table removed_record (
  id bigint not null auto_increment,
  kind enum('account', 'profile') not null,
  company_id varchar(64) default null,
  record_id uuid not null,
  removed_at datetime(6) not null default utc_timestamp(6),
  snapshot json not null,
  primary key (id),
  key ix_removed_record_company_id_record_id (company_id, record_id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
