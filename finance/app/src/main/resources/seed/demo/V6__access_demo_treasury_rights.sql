-- O perfil "Consulta" passa a ver também a tesouraria, com os saldos, e a regra pessoal da conta "cadastro" os tira dela. Como na V4, só
-- se o perfil e a pessoa ainda estão lá.
insert into access_profile_right (company_id, profile_id, permission_key)
select company_id, id, 'treasury.open' from access_profile where id = '00000000-0000-4000-8000-000000000101'
union all
select company_id, id, 'treasury.data.balances' from access_profile where id = '00000000-0000-4000-8000-000000000101';

insert into person_rule (company_id, account_id, permission_key, decision)
select company_id, account_id, 'treasury.data.balances', 'deny' from user_policy
where company_id = 'matriz' and account_id = '00000000-0000-4000-8000-000000000003';
