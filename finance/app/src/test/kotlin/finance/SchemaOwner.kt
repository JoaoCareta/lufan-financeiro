package finance

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource

/** Conta dona do esquema, a das migrações; sem a separação (fora da verificação), a mesma da API. */
fun schemaOwner() = JdbcTemplate(
    DriverManagerDataSource(
        System.getenv("DB_URL"),
        System.getenv("DB_MIGRATE_USER") ?: System.getenv("DB_USER"),
        System.getenv("DB_MIGRATE_PASSWORD") ?: System.getenv("DB_PASSWORD"),
    ),
)
