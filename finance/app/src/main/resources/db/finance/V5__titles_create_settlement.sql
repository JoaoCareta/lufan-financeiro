-- As liquidações dos títulos e os estornos delas (ADR 0025). Nenhuma linha muda depois de gravada: a chave do estorno é única por
-- liquidação, e a chave estrangeira de cada tabela para o caixa impede dar baixa sem o dinheiro ter passado por ele.

create table title_settlement (
  company_id varchar(64) not null,
  -- O mesmo id do movimento no caixa: a chave estrangeira impede a liquidação sem ele.
  id uuid not null,
  title_id uuid not null,
  settled_on date not null,
  principal decimal(18, 2) not null,
  interest decimal(18, 2) not null,
  fine decimal(18, 2) not null,
  discount decimal(18, 2) not null,
  account_id uuid not null,
  method enum('cash', 'pix', 'card', 'boleto', 'transfer') not null,
  request_id uuid not null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  unique key uq_title_settlement_company_id_request_id (company_id, request_id),
  key ix_title_settlement_company_id_settled_on (company_id, settled_on),
  constraint fk_title_settlement_id foreign key (company_id, id) references cash_movement (company_id, id),
  constraint fk_title_settlement_title_id foreign key (company_id, title_id) references title (company_id, id),
  constraint fk_title_settlement_account_id foreign key (company_id, account_id) references financial_account (company_id, id),
  constraint ck_title_settlement_principal check (principal > 0),
  constraint ck_title_settlement_extras check (interest >= 0 and fine >= 0 and discount >= 0),
  constraint ck_title_settlement_discount check (discount < principal + interest + fine)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table title_settlement_reversal (
  company_id varchar(64) not null,
  id uuid not null,
  settlement_id uuid not null,
  reversed_on date not null,
  reason varchar(500) not null,
  request_id uuid not null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  unique key uq_title_settlement_reversal_company_id_settlement_id (company_id, settlement_id),
  unique key uq_title_settlement_reversal_company_id_request_id (company_id, request_id),
  key ix_title_settlement_reversal_company_id_reversed_on (company_id, reversed_on),
  constraint fk_title_settlement_reversal_id foreign key (company_id, id) references cash_movement (company_id, id),
  constraint fk_title_settlement_reversal_settlement_id foreign key (company_id, settlement_id) references title_settlement (company_id, id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

delimiter $$

create trigger title_settlement_append_only_delete before delete on title_settlement for each row
signal sqlstate '45000' set message_text = 'A liquidação só aceita inclusão'$$

create trigger title_settlement_append_only_update before update on title_settlement for each row
signal sqlstate '45000' set message_text = 'A liquidação só aceita inclusão'$$

create trigger title_settlement_reversal_append_only_delete before delete on title_settlement_reversal for each row
signal sqlstate '45000' set message_text = 'A liquidação só aceita inclusão'$$

create trigger title_settlement_reversal_append_only_update before update on title_settlement_reversal for each row
signal sqlstate '45000' set message_text = 'A liquidação só aceita inclusão'$$

delimiter ;
