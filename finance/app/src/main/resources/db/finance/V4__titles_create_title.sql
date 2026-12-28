-- Os títulos a pagar e a receber, um por parcela (ADR 0024). A linha muda com a edição, a liquidação e o cancelamento. A situação sai do
-- saldo e do motivo do cancelamento, e o vencido, do dia da empresa: nenhum dos dois é gravado. O cancelado guarda o saldo que tinha.

create table title (
  company_id varchar(64) not null,
  id uuid not null,
  -- A chave do pedido que lançou, e a identidade do parcelamento: as parcelas irmãs têm a mesma.
  plan_id uuid not null,
  installment smallint not null,
  installments smallint not null,
  kind enum('payable', 'receivable') not null,
  party_id uuid default null,
  account_id uuid not null,
  description varchar(160) not null,
  document varchar(60) default null,
  note varchar(500) default null,
  -- O primeiro dia do mês de competência.
  competence date not null,
  due_date date not null,
  amount decimal(18, 2) not null,
  balance decimal(18, 2) not null,
  -- Preenchido, o título está cancelado.
  cancellation_reason varchar(500) default null,
  revision int not null,
  primary key (company_id, id),
  unique key uq_title_company_id_plan_id_installment (company_id, plan_id, installment),
  key ix_title_company_id_kind_due_date_id (company_id, kind, due_date, id),
  constraint fk_title_company_id foreign key (company_id) references company (id),
  constraint fk_title_party_id foreign key (company_id, party_id) references party (company_id, id),
  constraint fk_title_account_id foreign key (company_id, account_id) references chart_account (company_id, id),
  constraint ck_title_installment check (installment between 1 and installments),
  constraint ck_title_party check (kind = 'payable' or party_id is not null),
  constraint ck_title_competence check (dayofmonth(competence) = 1),
  constraint ck_title_amount check (amount > 0),
  constraint ck_title_balance check (balance between 0 and amount)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
