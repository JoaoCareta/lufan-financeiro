-- As tabelas de Parceiros: um cadastro só para cliente, fornecedor e colaborador de cada empresa.
-- A chave leva a empresa junto do id: quem aponta para um parceiro nunca aponta para o de outra empresa.

create table party (
  company_id varchar(64) not null,
  id uuid not null,
  name varchar(160) not null,
  document varchar(14) default null,
  email varchar(254) default null,
  phone varchar(40) default null,
  address varchar(255) default null,
  active boolean not null,
  revision int not null,
  -- A chave do pedido que criou o parceiro: o mesmo pedido enviado de novo não cria outro.
  request_id uuid not null,
  primary key (company_id, id),
  unique key uq_party_company_id_document (company_id, document),
  unique key uq_party_company_id_request_id (company_id, request_id),
  constraint fk_party_company_id foreign key (company_id) references company (id),
  -- A coluna é binária: com pontuação ou minúsculas, a chave única deixaria passar o mesmo documento duas vezes.
  constraint ck_party_document check (document regexp '^([0-9]{11}|[0-9A-Z]{12}[0-9]{2})$'),
  constraint ck_party_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table party_role (
  company_id varchar(64) not null,
  party_id uuid not null,
  role enum('customer', 'supplier', 'employee') not null,
  primary key (company_id, party_id, role),
  constraint fk_party_role_party_id foreign key (company_id, party_id) references party (company_id, id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
