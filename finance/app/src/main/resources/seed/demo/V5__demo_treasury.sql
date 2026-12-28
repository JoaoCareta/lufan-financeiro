-- As contas financeiras inventadas de cada empresa da demonstração, e uma transferência na matriz.
insert into financial_account
  (company_id, id, name, kind, bank, branch, account_number, opened_on, opening, active, revision, request_id) values
  ('matriz', '00000000-0000-4000-8000-000000000401', 'Banco Modelo', 'bank', 'Banco Modelo', '0001', '12345-6', '2026-10-01', 5000.00, true, 1, '00000000-0000-4000-8000-000000000401'),
  ('matriz', '00000000-0000-4000-8000-000000000402', 'Caixa', 'cash', null, null, null, '2026-10-01', 300.00, true, 1, '00000000-0000-4000-8000-000000000402'),
  ('matriz', '00000000-0000-4000-8000-000000000403', 'Conta Encerrada', 'bank', 'Banco Antigo', null, null, '2026-10-01', 0.00, false, 2, '00000000-0000-4000-8000-000000000403'),
  ('filial', '00000000-0000-4000-8000-000000000411', 'Banco da Filial', 'bank', 'Banco Modelo', '0002', '65432-1', '2026-10-01', 1500.00, true, 1, '00000000-0000-4000-8000-000000000411'),
  ('outra', '00000000-0000-4000-8000-000000000421', 'Banco da Outra Empresa', 'bank', 'Banco Modelo', '0003', '11111-1', '2026-10-01', 800.00, true, 1, '00000000-0000-4000-8000-000000000421');

insert into treasury_transfer
  (company_id, id, from_account_id, to_account_id, occurred_on, amount, description, request_id) values
  ('matriz', '00000000-0000-4000-8000-000000000431', '00000000-0000-4000-8000-000000000401', '00000000-0000-4000-8000-000000000402', '2026-11-10', 500.00, 'Reforço do caixa', '00000000-0000-4000-8000-000000000431');

insert into cash_movement (company_id, id, account_id, occurred_on, amount, description, transfer_id) values
  ('matriz', '00000000-0000-4000-8000-000000000441', '00000000-0000-4000-8000-000000000401', '2026-11-10', -500.00, 'Reforço do caixa', '00000000-0000-4000-8000-000000000431'),
  ('matriz', '00000000-0000-4000-8000-000000000442', '00000000-0000-4000-8000-000000000402', '2026-11-10', 500.00, 'Reforço do caixa', '00000000-0000-4000-8000-000000000431');
