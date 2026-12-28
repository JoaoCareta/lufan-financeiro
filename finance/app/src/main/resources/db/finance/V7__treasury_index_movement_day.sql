-- O fluxo de caixa soma os movimentos de todas as contas por dia, e a chave do extrato começa pela conta. Sem esta, o fluxo de um mês lê
-- todos os movimentos da empresa.
alter table cash_movement add key ix_cash_movement_company_id_occurred_on (company_id, occurred_on);
