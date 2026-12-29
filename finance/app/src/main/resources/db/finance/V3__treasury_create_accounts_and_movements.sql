-- As tabelas da Tesouraria: as contas financeiras, as transferências entre elas e os lançamentos do caixa. A conta não guarda saldo: ele
-- é o inicial mais a soma dos lançamentos (ADR 0023). A chave leva a empresa junto do id: nada aponta para a conta de outra empresa.

create table financial_account (
  company_id varchar(64) not null,
  id uuid not null,
  name varchar(160) not null,
  kind enum('bank', 'cash') not null,
  bank varchar(80) default null,
  branch varchar(20) default null,
  account_number varchar(20) default null,
  opened_on date not null,
  opening decimal(18, 2) not null,
  active boolean not null,
  revision int not null,
  request_id uuid not null,
  primary key (company_id, id),
  unique key uq_financial_account_company_id_name (company_id, name),
  unique key uq_financial_account_company_id_request_id (company_id, request_id),
  constraint fk_financial_account_company_id foreign key (company_id) references company (id),
  constraint ck_financial_account_bank check ((kind = 'bank') = (bank is not null)),
  constraint ck_financial_account_details check (bank is not null or (branch is null and account_number is null)),
  constraint ck_financial_account_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table treasury_transfer (
  company_id varchar(64) not null,
  id uuid not null,
  from_account_id uuid not null,
  to_account_id uuid not null,
  occurred_on date not null,
  amount decimal(18, 2) not null,
  description varchar(160) not null,
  reverses_id uuid default null,
  request_id uuid not null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  -- Nulo em toda transferência que não é estorno; repetido, seria o segundo estorno da mesma.
  unique key uq_treasury_transfer_company_id_reverses_id (company_id, reverses_id),
  unique key uq_treasury_transfer_company_id_request_id (company_id, request_id),
  constraint fk_treasury_transfer_from_account_id foreign key (company_id, from_account_id) references financial_account (company_id, id),
  constraint fk_treasury_transfer_to_account_id foreign key (company_id, to_account_id) references financial_account (company_id, id),
  constraint fk_treasury_transfer_reverses_id foreign key (company_id, reverses_id) references treasury_transfer (company_id, id),
  constraint ck_treasury_transfer_amount check (amount > 0),
  constraint ck_treasury_transfer_accounts check (from_account_id <> to_account_id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table cash_movement (
  company_id varchar(64) not null,
  id uuid not null,
  -- A ordem de chegada, que desempata os movimentos do mesmo dia. Tem buracos e não é número de documento.
  entry_number bigint not null auto_increment,
  account_id uuid not null,
  occurred_on date not null,
  -- Com sinal: entrada positiva, saída negativa.
  amount decimal(18, 2) not null,
  description varchar(160) not null,
  -- Só o movimento de uma transferência entre contas próprias a tem; ela não é receita nem despesa.
  transfer_id uuid default null,
  reverses_id uuid default null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  unique key uq_cash_movement_entry_number (entry_number),
  unique key uq_cash_movement_company_id_reverses_id (company_id, reverses_id),
  key ix_cash_movement_statement (company_id, account_id, occurred_on, entry_number, amount),
  constraint fk_cash_movement_account_id foreign key (company_id, account_id) references financial_account (company_id, id),
  constraint fk_cash_movement_transfer_id foreign key (company_id, transfer_id) references treasury_transfer (company_id, id),
  constraint fk_cash_movement_reverses_id foreign key (company_id, reverses_id) references cash_movement (company_id, id),
  constraint ck_cash_movement_amount check (amount <> 0)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

delimiter $$

create trigger treasury_transfer_append_only_delete before delete on treasury_transfer for each row
signal sqlstate '45000' set message_text = 'O caixa só aceita inclusão'$$

create trigger treasury_transfer_append_only_update before update on treasury_transfer for each row
signal sqlstate '45000' set message_text = 'O caixa só aceita inclusão'$$

create trigger cash_movement_append_only_delete before delete on cash_movement for each row
signal sqlstate '45000' set message_text = 'O caixa só aceita inclusão'$$

create trigger cash_movement_append_only_update before update on cash_movement for each row
signal sqlstate '45000' set message_text = 'O caixa só aceita inclusão'$$

delimiter ;
