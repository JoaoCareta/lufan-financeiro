-- Parceiros inventados em cada empresa da demonstração. Os documentos são números de teste, que fecham o dígito verificador: um é
-- o exemplo público do CNPJ com letras, e os outros repetem ou seguem a sequência dos algarismos. Cada empresa tem o próprio
-- cadastro: a papelaria está em duas.
insert into party (company_id, id, name, document, email, phone, address, active, revision, request_id) values
  ('matriz', '00000000-0000-4000-8000-000000000201', 'Papelaria Modelo', '11222333000181', 'contato@papelaria-modelo.example', '(11) 5555-0101', 'Rua de Exemplo, 100, São Paulo, SP', true, 1, '00000000-0000-4000-8000-000000000201'),
  ('matriz', '00000000-0000-4000-8000-000000000202', 'Cliente Exemplo', '12ABC34501DE35', 'financeiro@cliente-exemplo.example', '(11) 5555-0102', 'Avenida Fictícia, 200, São Paulo, SP', true, 1, '00000000-0000-4000-8000-000000000202'),
  ('matriz', '00000000-0000-4000-8000-000000000203', 'Transportadora Fictícia', '11111111000191', 'contato@transportadora-ficticia.example', '(11) 5555-0103', null, true, 1, '00000000-0000-4000-8000-000000000203'),
  ('matriz', '00000000-0000-4000-8000-000000000204', 'Pessoa Colaboradora', '12345678909', 'colaboradora@demonstracao.example', null, null, true, 1, '00000000-0000-4000-8000-000000000204'),
  ('matriz', '00000000-0000-4000-8000-000000000205', 'Fornecedor Antigo', '22222222000191', null, null, null, false, 2, '00000000-0000-4000-8000-000000000205'),
  ('matriz', '00000000-0000-4000-8000-000000000206', 'Ângela Sem Documento', null, null, '(11) 5555-0106', null, true, 1, '00000000-0000-4000-8000-000000000206'),
  ('filial', '00000000-0000-4000-8000-000000000211', 'Papelaria Modelo', '11222333000181', 'contato@papelaria-modelo.example', '(21) 5555-0111', 'Rua de Exemplo, 300, Rio de Janeiro, RJ', true, 1, '00000000-0000-4000-8000-000000000211'),
  ('filial', '00000000-0000-4000-8000-000000000212', 'Colaborador da Filial', '98765432100', null, null, null, true, 1, '00000000-0000-4000-8000-000000000212'),
  ('outra', '00000000-0000-4000-8000-000000000221', 'Cliente da Outra Empresa', '33333333000191', 'contato@cliente-da-outra.example', '(31) 5555-0121', null, true, 1, '00000000-0000-4000-8000-000000000221'),
  ('outra', '00000000-0000-4000-8000-000000000222', 'Fornecedor da Outra Empresa', null, null, null, null, true, 1, '00000000-0000-4000-8000-000000000222');

insert into party_role (company_id, party_id, role) values
  ('matriz', '00000000-0000-4000-8000-000000000201', 'supplier'),
  ('matriz', '00000000-0000-4000-8000-000000000202', 'customer'),
  ('matriz', '00000000-0000-4000-8000-000000000203', 'customer'),
  ('matriz', '00000000-0000-4000-8000-000000000203', 'supplier'),
  ('matriz', '00000000-0000-4000-8000-000000000204', 'employee'),
  ('matriz', '00000000-0000-4000-8000-000000000205', 'supplier'),
  ('matriz', '00000000-0000-4000-8000-000000000206', 'customer'),
  ('filial', '00000000-0000-4000-8000-000000000211', 'supplier'),
  ('filial', '00000000-0000-4000-8000-000000000212', 'employee'),
  ('outra', '00000000-0000-4000-8000-000000000221', 'customer'),
  ('outra', '00000000-0000-4000-8000-000000000222', 'supplier');
