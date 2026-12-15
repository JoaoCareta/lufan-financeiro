package finance.access.domain

import finance.shared.kernel.Keyed

/** Ação gravada no histórico de acesso (`access_audit.action`). */
enum class AuditAction(override val key: String) : Keyed {
    ACCOUNT_CREATE("account.create"),
    ACCOUNT_UPDATE("account.update"),
    ACCOUNT_REMOVE("account.remove"),
    ACCOUNT_PASSWORD_RESET("account.password.reset"),
    ADMIN_GRANT("admin.grant"),
    ADMIN_REVOKE("admin.revoke"),
    PROFILE_CREATE("profile.create"),
    PROFILE_UPDATE("profile.update"),
    PROFILE_REMOVE("profile.remove"),
    ACCESS_RULE("access.rule"),
    ACCESS_PROFILE("access.profile"),

    /** Negativa ao montar o contexto: conta inativa ou fora do grupo da empresa. */
    CONTEXT_READ("context.read"),
    ;

    override fun toString() = key
}

/** Resultado gravado em `access_audit.result`. */
const val AUDIT_ALLOWED = "allowed"
const val AUDIT_DENIED = "denied"
