-- Callback do Flyway, sem checksum: roda na conexão de cada migração, antes dela. O servidor pode criar bancos com outra
-- collation, e uma tabela criada sem collation explícita não aceitaria chave estrangeira para as demais. Alterar o banco
-- atual também atualiza a collation da sessão, que é a usada pelas tabelas novas.
alter database character set utf8mb4 collate utf8mb4_nopad_bin;
