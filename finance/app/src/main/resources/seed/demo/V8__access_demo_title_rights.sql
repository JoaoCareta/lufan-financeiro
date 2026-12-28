-- O perfil "Consulta" passa a ver também as contas a pagar e a receber. Como na V4, só se o perfil ainda está lá.
insert into access_profile_right (company_id, profile_id, permission_key)
select company_id, id, 'payables.open' from access_profile where id = '00000000-0000-4000-8000-000000000101'
union all
select company_id, id, 'receivables.open' from access_profile where id = '00000000-0000-4000-8000-000000000101';
