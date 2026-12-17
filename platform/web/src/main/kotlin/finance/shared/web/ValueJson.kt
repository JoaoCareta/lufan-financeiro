package finance.shared.web

import finance.shared.kernel.Money
import finance.shared.kernel.Shown
import org.springframework.beans.factory.config.BeanFactoryPostProcessor
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component
import tools.jackson.core.JsonGenerator
import tools.jackson.core.StreamReadConstraints
import tools.jackson.databind.SerializationContext
import tools.jackson.databind.ValueSerializer
import tools.jackson.databind.cfg.EnumFeature
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.ser.std.ToStringSerializer

/**
 * `Money` trafega como texto decimal, para não perder precisão no navegador. Enums trafegam pelo `toString`, que nos enums
 * `Keyed` é a chave estável do contrato (as entradas Kotlin ficam em maiúsculas). Numa rota, o controlador recebe o texto e
 * o lê com `keyed`: a conversão do Spring aceitaria também o nome da constante.
 */
@Configuration
class ValueJson {
    @Bean
    fun kernelValues(): SimpleModule = SimpleModule("kernel-values")
        .addSerializer(Money::class.java, ToStringSerializer.instance)
        .addSerializer(Shown::class.java, ShownText)

    @Bean
    fun keyedEnums() = JsonMapperBuilderCustomizer { it.keyedEnums() }
}

/**
 * Liga os [READ_LIMITS] antes de qualquer bean. O Spring cria a fábrica do `JsonMapper` antes de ler os personalizadores, e
 * um bean que pede o mapper cedo o faria nascer sem eles; um pós-processador da fábrica de beans roda antes de todos.
 */
@Component
class ReadLimits : BeanFactoryPostProcessor {
    override fun postProcessBeanFactory(beanFactory: ConfigurableListableBeanFactory) =
        StreamReadConstraints.overrideDefaultStreamReadConstraints(READ_LIMITS)
}

/** Escreve em português o que a tela mostra como veio: o nome de uma conta, as ações liberadas ou o próprio texto. */
object ShownText : ValueSerializer<Shown>() {
    fun text(value: Shown): String = when (value) {
        is Shown.Plain -> value.text
        is Shown.Account -> if (value.removed) "${value.name} (Removido)" else value.name
        is Shown.Granted -> value.actions.joinToString(", ").ifBlank { "Sem acesso" }
    }

    override fun serialize(value: Shown, gen: JsonGenerator, context: SerializationContext) {
        gen.writeString(text(value))
    }
}

/** Um cadastro ou um lançamento cabe com folga; um documento de vários megabytes ou um número de mil dígitos, não. */
val READ_LIMITS: StreamReadConstraints = StreamReadConstraints.builder()
    .maxDocumentLength(4L * 1024 * 1024)
    .maxStringLength(1024 * 1024)
    .maxNumberLength(40)
    .maxNestingDepth(64)
    .maxNameLength(256)
    .build()

/** O número é recusado: seria a posição do valor no enum, e reordená-lo mudaria em silêncio o que o cliente pede. */
fun JsonMapper.Builder.keyedEnums(): JsonMapper.Builder =
    enable(EnumFeature.WRITE_ENUMS_USING_TO_STRING, EnumFeature.READ_ENUMS_USING_TO_STRING, EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
