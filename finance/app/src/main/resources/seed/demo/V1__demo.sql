-- A demonstração: dois grupos que entram pelo mesmo realm, três empresas e uma conta para cada acesso. Só dados inventados. Os
-- ids são os do Demo.kt dos testes, e cada conta tem no infra/realm.json o mesmo id, login, nome e e-mail.
insert into business_group (id, name) values
  ('grupo-demo', 'Grupo Demonstração'),
  ('outro-grupo', 'Outro Grupo');

insert into company (id, group_id, name) values
  ('matriz', 'grupo-demo', 'Matriz'),
  ('filial', 'grupo-demo', 'Filial'),
  ('outra', 'outro-grupo', 'Outra Empresa');

-- O endereço aberto escolhe o cliente: no ambiente local, o primeiro grupo.
insert into tenant (group_id, issuer, jwks_uri, realm, web_host) values
  ('grupo-demo', '${issuer}', '${jwks}', 'demonstracao', 'localhost'),
  ('outro-grupo', '${issuer}', '${jwks}', 'demonstracao', null);

insert into account (id, group_id, issuer, subject, name, directory_login, email) values
  ('00000000-0000-4000-8000-000000000001', 'grupo-demo', '${issuer}', '00000000-0000-4000-8000-000000000001', 'Pessoa Administradora', 'administrador', 'administrador@demonstracao.example'),
  ('00000000-0000-4000-8000-000000000002', 'grupo-demo', '${issuer}', '00000000-0000-4000-8000-000000000002', 'Pessoa de Consulta', 'consulta', 'consulta@demonstracao.example'),
  ('00000000-0000-4000-8000-000000000003', 'grupo-demo', '${issuer}', '00000000-0000-4000-8000-000000000003', 'Pessoa de Cadastro', 'cadastro', 'cadastro@demonstracao.example'),
  ('00000000-0000-4000-8000-000000000004', 'grupo-demo', '${issuer}', '00000000-0000-4000-8000-000000000004', 'Pessoa Sem Concessão', 'sem-concessao', 'sem-concessao@demonstracao.example'),
  ('00000000-0000-4000-8000-000000000005', 'outro-grupo', '${issuer}', '00000000-0000-4000-8000-000000000005', 'Administradora do Outro Grupo', 'administrador-outro', 'administrador-outro@demonstracao.example');

insert into access_profile (id, company_id, name, description) values
  ('00000000-0000-4000-8000-000000000101', 'matriz', 'Consulta', 'Consulta os parceiros com documentos e contatos');

insert into access_profile_right (profile_id, permission_key) values
  ('00000000-0000-4000-8000-000000000101', 'parties.open'),
  ('00000000-0000-4000-8000-000000000101', 'parties.data.contacts');

insert into user_policy (company_id, account_id, group_id, administrator, profile_id) values
  ('matriz', '00000000-0000-4000-8000-000000000001', 'grupo-demo', true, null),
  ('filial', '00000000-0000-4000-8000-000000000001', 'grupo-demo', true, null),
  ('matriz', '00000000-0000-4000-8000-000000000002', 'grupo-demo', false, '00000000-0000-4000-8000-000000000101'),
  ('matriz', '00000000-0000-4000-8000-000000000003', 'grupo-demo', false, '00000000-0000-4000-8000-000000000101'),
  ('matriz', '00000000-0000-4000-8000-000000000004', 'grupo-demo', false, null),
  ('outra', '00000000-0000-4000-8000-000000000005', 'outro-grupo', true, null);

-- A conta "cadastro" tem o mesmo perfil da "consulta"; a regra pessoal tira dela os documentos e os contatos.
insert into person_rule (company_id, account_id, permission_key, decision) values
  ('matriz', '00000000-0000-4000-8000-000000000003', 'parties.data.contacts', 'deny');
