-- O perfil "Consulta" passa a ver também os relatórios. Como na V4, só se o perfil ainda está lá.
insert into access_profile_right (company_id, profile_id, permission_key)
select company_id, id, 'reports.open' from access_profile where id = '00000000-0000-4000-8000-000000000101';
