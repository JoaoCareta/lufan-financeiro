-- O perfil "Consulta" passa a ver também o plano de contas. A demonstração guarda o que se faz nela: se alguém excluiu o perfil,
-- não há a quem dar o direito, e a atualização segue. O arquivo é do Acesso, o dono da tabela que ele lê.
insert into access_profile_right (company_id, profile_id, permission_key)
select company_id, id, 'chart.open' from access_profile where id = '00000000-0000-4000-8000-000000000101';
