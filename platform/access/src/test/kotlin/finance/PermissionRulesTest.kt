package finance

import finance.access.api.AuditedOperation
import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.domain.AuditAction
import finance.access.domain.Decision
import finance.access.domain.PermissionCatalog
import finance.access.domain.PersonRule
import finance.access.domain.grants
import finance.access.domain.ruleChanges
import finance.access.domain.validatePermissionKey
import finance.access.domain.validateRequirements
import finance.access.domain.validateRules
import finance.shared.kernel.DomainError
import finance.shared.kernel.Keyed
import finance.shared.kernel.keyed
import finance.shared.kernel.stored
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Catálogo de permissões e regras pessoais, sem banco. */
@Tag("unit")
class PermissionRulesTest {
    private val options = PermissionCatalog.modules.flatMap { it.actions + it.fields }

    private fun allow(key: String) = PersonRule(key, Decision.ALLOW)

    private fun deny(key: String) = PersonRule(key, Decision.DENY)

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    @Test fun theCatalogNamesEveryPermissionOnce() {
        assertEquals(Permission.entries.map { it.key }.sorted(), options.map { it.key.key }.sorted())
        assertEquals(Permission.entries.map { it.key }.toSet(), PermissionCatalog.keys)
        val names = listOf(
            "parties" to "Parceiros",
            "chart" to "Plano de contas",
            "treasury" to "Tesouraria",
            "payables" to "Contas a pagar",
            "receivables" to "Contas a receber",
            "reports" to "Gestão",
            "admin" to "Permissões",
        )
        assertEquals(names, PermissionCatalog.modules.map { it.id to it.name })
        val parties = PermissionCatalog.modules.first()
        assertEquals(listOf("Consultar", "Cadastrar e alterar"), parties.actions.map { it.label })
        assertEquals(listOf("Documentos e contatos"), parties.fields.map { it.label })
        for (module in PermissionCatalog.modules) for (option in module.actions + module.fields) assertEquals(module.id, option.key.module)
    }

    /** A consulta é a primeira ação e não exige nada; todo o resto do módulo a exige, e a exigência não deixa outra de fora. */
    @Test fun everyOptionRequiresTheConsultationOfItsModule() {
        for (module in PermissionCatalog.modules) {
            val (consult, others) = (module.actions + module.fields).let { it.first() to it.drop(1) }
            assertEquals(emptyList<Permission>(), consult.requires, module.id)
            for (option in others) {
                assertTrue(consult.key in option.requires, option.key.key)
                for (required in option.requires) assertTrue(option.requires.containsAll(PermissionCatalog.requires(required.key)))
            }
        }
        assertEquals(listOf(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS), PermissionCatalog.requires("parties.write"))
        assertEquals(listOf(Permission.CHART_OPEN), PermissionCatalog.requires("chart.write"))
        for (key in listOf("treasury.write", "treasury.transfer")) {
            assertEquals(listOf(Permission.TREASURY_OPEN, Permission.TREASURY_BALANCES), PermissionCatalog.requires(key), key)
        }
        for ((module, consult) in listOf("payables" to Permission.PAYABLES_OPEN, "receivables" to Permission.RECEIVABLES_OPEN)) {
            for (action in listOf("write", "settle")) {
                assertEquals(listOf(consult), PermissionCatalog.requires("$module.$action"), "$module.$action")
            }
        }
        assertEquals(emptyList<Permission>(), PermissionCatalog.requires("inexistente.open"))
    }

    @Test fun aWholeRecordShowsTheConsultationAndEveryField() {
        assertEquals(listOf(Permission.ADMIN_OPEN), PermissionCatalog.wholeRecord(CompanyModule.ADMINISTRATION))
        assertEquals(
            listOf(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS),
            PermissionCatalog.wholeRecord(CompanyModule.PARTIES),
        )
    }

    @Test fun everyKeyedEnumWritesItsOwnKey() {
        for (entry in CompanyModule.entries + AuditedOperation.entries + Permission.entries + Decision.entries + AuditAction.entries) {
            assertEquals((entry as Keyed).key, entry.toString())
        }
    }

    @Test fun storedDecisionsResolveAndAnUnknownOneIsCorruptData() {
        assertEquals(Decision.DENY, stored<Decision>("deny"))
        assertEquals(null, keyed<Decision>("DENY"))
        assertEquals("Chave desconhecida: DENY", assertThrows<IllegalStateException> { stored<Decision>("DENY") }.message)
    }

    @Test fun rulesAreUniqueKnownAndNeverGrantTheAdministration() {
        validateRules(listOf(allow("parties.open"), deny("parties.write")))
        assertEquals("Regra repetida", refusal { validateRules(listOf(allow("parties.open"), deny("parties.open"))) })
        assertEquals("Permissão inválida", refusal { validateRules(listOf(allow("inexistente.open"))) })
        validatePermissionKey("parties.data.contacts")
        assertEquals("Permissão inválida", refusal { validatePermissionKey("admin.open") })
    }

    @Test fun thePersonalRuleDecidesAndWithoutItTheProfile() {
        val granted = grants(listOf(allow("a.open"), deny("b.open")), setOf("b.open", "c.open"))
        assertEquals(listOf(true, false, true, false), listOf("a.open", "b.open", "c.open", "d.open").map(granted))
    }

    /** No perfil, cada ação e cada campo vêm com o que exigem; a recusa diz o que marcar. */
    @Test fun aRightComesWithWhatItRequires() {
        fun check(vararg rights: String) = validateRequirements({ it in rights })
        check()
        check("parties.open")
        check("parties.open", "parties.data.contacts")
        check("parties.open", "parties.write", "parties.data.contacts")
        assertEquals(
            "Marque Consultar e Documentos e contatos em Parceiros para Cadastrar e alterar",
            refusal { check("parties.write") },
        )
        assertEquals(
            "Marque Documentos e contatos em Parceiros para Cadastrar e alterar",
            refusal { check("parties.open", "parties.write") },
        )
        assertEquals("Marque Consultar em Parceiros para Documentos e contatos", refusal { check("parties.data.contacts") })
    }

    /** No cadastro, só a falta que a própria gravação cria a impede; a que já existia, por um perfil que encolheu, não. */
    @Test fun onlyTheGapThisEditOpensIsRefused() {
        val reader = setOf("parties.open")
        val contacts = listOf(allow("parties.data.contacts"))
        validateRequirements(grants(contacts, reader))
        val broken = grants(contacts, emptySet())
        val message = "Marque Consultar em Parceiros para Documentos e contatos"
        assertEquals(message, refusal { validateRequirements(broken) })
        assertEquals(message, refusal { validateRequirements(broken, before = grants(contacts, reader)) })
        validateRequirements(broken, before = broken)
        assertEquals(
            "Marque Consultar e Documentos e contatos em Parceiros para Cadastrar e alterar",
            refusal { validateRequirements(grants(listOf(allow("parties.write")), emptySet()), before = broken) },
        )
        // Diminuir a falta que já existia não abre outra: antes faltavam a consulta e os contatos, agora só a consulta.
        val write = listOf(allow("parties.write"))
        validateRequirements(grants(write, setOf("parties.open")), before = grants(write, emptySet()))
        val denied = grants(listOf(deny("parties.open")), setOf("parties.open", "parties.data.contacts"))
        assertEquals(message, refusal { validateRequirements(denied) })
    }

    @Test fun ruleChangesListEachKeyThatChanged() {
        val before = listOf(allow("parties.open"), deny("parties.write"), allow("parties.data.contacts"))
        val after = listOf(deny("parties.open"), allow("parties.data.contacts"), allow("outra.open"))
        assertEquals(
            listOf("parties.open" to "allow → deny", "parties.write" to "deny → inherit", "outra.open" to "inherit → allow"),
            ruleChanges(before, after),
        )
        assertEquals(emptyList<Pair<String, String>>(), ruleChanges(before, before.reversed()))
    }
}
