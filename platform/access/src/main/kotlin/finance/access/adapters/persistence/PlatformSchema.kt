package finance.access.adapters.persistence

import finance.shared.adapters.persistence.SchemaModule
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** O módulo de esquema do Acesso: sobe primeiro e sem linha de base, para recusar um banco que tem tabelas de outro sistema. */
@Configuration
class PlatformSchema {
    @Bean
    fun platformSchemaModule() = SchemaModule("platform", "db/platform", order = 10, baseline = false)
}
