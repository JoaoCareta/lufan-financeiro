-- O DRE por competência soma os títulos de um período. Sem esta chave, o de um mês lê todos os títulos da empresa.
alter table title add key ix_title_company_id_competence (company_id, competence);
