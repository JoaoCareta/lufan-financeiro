-- O fluxo de caixa soma os movimentos de todas as contas por dia, e a chave do extrato começa pela conta. Sem esta, o fluxo de um mês lê
-- todos os movimentos da empresa. A transferência e o valor vão na chave para a soma não abrir a linha: sem eles, o banco prefere ler a
-- tabela inteira num período de 12 meses.
alter table cash_movement add key ix_cash_movement_daily (company_id, occurred_on, transfer_id, amount);
