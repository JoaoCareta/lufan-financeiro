"""Exige os cenários de aceite entre os testes aprovados nesta execução: renomear ou apagar a prova de um deles reprova, e o contexto
sem cenário também."""
import json

from junit import PASSED, all_reports, cases, summary
from modules import ROOT, contexts

# Contexto (o segundo nome do pacote) → cenário → a classe do Gradle, ou o arquivo do Vitest ou do Playwright, e os testes que o provam.
SCENARIOS = {
    "access": {
        "negativa-por-padrao": ("finance.AccessDecisionsTest", [
            "anUnknownAccountOrOneOutsideTheCompanyIsRefused", "wholeRecordsNeedEveryProtectedFieldOfTheirOwnModule",
            "theAdvertisedActionsFollowEachChangeWithTheSameToken"]),
        "isolamento-entre-clientes": ("finance.TenantIsolationTest", [
            "anAdministratorOfOneClientReachesNothingOfTheOther", "idsOfTheOtherClientAreNotFoundThroughTheOwnCompany",
            "noListShowsARecordOfTheOtherClient", "noReportCountsAFactOfTheOtherClient",
            "aSuspendedClientLosesAccessAtOnceAndComesBackWhenReactivated"]),
        "administracao-de-pessoas": ("finance.UserAdministrationTest", [
            "promotionRenunciationAndRemovalTakeEffectOnTheNextRequest", "anAdministratorCannotTakeOverTheAccountOfAnother",
            "theLastAdministratorNeitherLeavesNorDropsTheRole", "aRefusalOfTheDirectoryUndoesTheWholeCommand"]),
        "historico-integro": ("finance.AuditTrailTest", [
            "historyAndRemovedRecordsOnlyAcceptNewRows", "repeatedDenialsWithinAMinuteBecomeOneLineWithACounter",
            "theApiAccountCannotChangeTheSchemaOrDropTheGuards", "aPersonOfAnotherClientIsNeverNamedInTheHistory"]),
        "negativas-simultaneas": ("finance.DenialPoolTest", ["simultaneousDenialsNeverWaitForEachOther"]),
        "comandos-em-corrida": ("finance.CommandRacesTest", [
            "profilesRaceToOneNameOneRevisionAndOneRemoval", "peopleRaceToOneLoginOneRevisionAndOneRemoval",
            "oneCreationSentTwiceLeavesOnePerson", "twoAdministratorsLeavingTogetherKeepOne"]),
        "sessao-na-tela": ("tests/account-context.test.tsx", [
            "cada pedido recusado relê o contexto, e não só o primeiro",
            "a renovação do token que falha pela rede mantém a empresa e o que foi digitado; a sessão encerrada fecha"]),
        "computador-compartilhado": ("access.spec.ts", [
            "a troca de pessoa no mesmo computador não mostra nada da anterior",
            "o administrador escolhe e retoma a empresa, e não alcança a do outro grupo"]),
        "endereco-forjado": ("history.spec.ts", ["o histórico guarda quem fez o quê, com a tentativa negada"]),
    },
    "parties": {
        "cadastro-de-parceiros": ("finance.PartiesTest", [
            "aPartyIsRegisteredReadAndEdited", "aRepeatedRequestReturnsTheFirstResult", "aDocumentBelongsToOnePartyOfTheCompany",
            "onlyTheDeactivationEntersTheHistory"]),
        "isolamento-de-parceiros": ("finance.PartiesTest", [
            "aPartyOfAnotherCompanyDoesNotExist", "theSameIdInAnotherCompanyIsAnotherParty"]),
        "campos-protegidos-do-parceiro": ("finance.CompanyFieldProjectionTest", [
            "contactsLeaveOnlyForWhoMaySeeThem", "whoDoesNotSeeTheDocumentDoesNotFindAPartyByIt", "writingTakesTheWholeRecord"]),
        "parceiros-em-corrida": ("finance.PartyRacesTest", [
            "oneRequestSentTwiceLeavesOneParty", "twoPartiesWithOneDocumentLeaveOne", "twoEditsOfOneRevisionLeaveOne"]),
        "telas-de-parceiros": ("parties.spec.ts", [
            "cadastra com a resposta perdida no caminho, edita, inativa e reativa um parceiro",
            "quem não vê os contatos consulta o parceiro sem eles, e a tela diz por quê",
            "com o formulário alterado, o Voltar, o menu e a troca de empresa perguntam antes de descartar",
            "o cadastro que mudou enquanto se editava avisa, e recarregar mostra o que está gravado"]),
    },
    "chart": {
        "plano-de-contas": ("finance.ChartRoutesTest", [
            "theTreeIsRegisteredReadAndEdited", "aRepeatedRequestReturnsTheFirstResult",
            "theSameIdInAnotherCompanyIsAnotherAccount", "whoOnlyReadsDoesNotWrite"]),
        "plano-de-contas-em-corrida": ("finance.ChartRacesTest", [
            "oneRequestSentTwiceLeavesOneRecord", "twoRecordsWithOneNameLeaveOne", "twoEditsOfOneRevisionLeaveOne"]),
        "telas-do-plano-de-contas": ("chart.spec.ts", [
            "cria um grupo e uma conta com a resposta perdida no caminho, renomeia, inativa e reativa",
            "quem só consulta vê o plano da empresa, sem nenhum comando"]),
    },
    "treasury": {
        "tesouraria": ("finance.TreasuryTest", [
            "anAccountIsRegisteredListedAndEdited", "aTransferMovesBothBalancesAndItsReversalReturnsThem",
            "theRunningBalanceContinuesAcrossPagesOfOneDay", "anOldReversalLeavesTheClosedMonthAlone",
            "aRepeatedTransferMovesTheCashOnce", "aReversalMayLeaveAnInactiveAccountWithBalance", "theLedgerRefusesUpdateAndDelete"]),
        "saldos-protegidos": ("finance.TreasuryFieldsTest", ["balancesLeaveOnlyForWhoMaySeeThem"]),
        "tesouraria-em-corrida": ("finance.TreasuryRacesTest", [
            "oneRequestSentTwiceMovesTheCashOnce", "twoReversalsLeaveOne", "anInactiveAccountNeverGetsATransfer",
            "twoEditsOfOneRevisionLeaveOne"]),
        "telas-da-tesouraria": ("treasury.spec.ts", [
            "cria duas contas, transfere com a resposta perdida no caminho, confere os saldos e o extrato, e estorna",
            "quem não vê os saldos lê os nomes das contas sem os valores, e a tela diz por quê"]),
    },
    "titles": {
        "titulos": ("finance.TitlesTest", [
            "aPlanIsIssuedReadAndEdited", "aLostAnswerIsRepeatedAfterASettlement", "theSameRequestWithOtherDataConflicts",
            "aPartyOrAnAccountOfAnotherCompanyIsRefused", "anInactivePartyStaysReadableAndIsRefusedInANewTitle",
            "aTitleOfTheOtherKindDoesNotExist", "whoOnlySeesReceivablesIsRefusedAtPayables", "theListFiltersAndTotals",
            "overdueFollowsTheDayOfTheCompany", "cancellingTwiceEntersTheHistoryOnce",
            "issuingAndEditingEnterTheHistoryOnce", "aRefusedIssueOrEditLeavesNoHistory", "thePagesCoverEveryTitleOnce"]),
        "titulos-em-corrida": ("finance.TitleRacesTest", [
            "oneRequestSentTwiceIssuesOnce", "twoEditsOfOneRevisionLeaveOne", "aCancellationAndAnEditNeverBothHold"]),
        "telas-dos-titulos": ("titles.spec.ts", [
            "lança em 3 vezes, liquida em parte, confere o caixa, estorna e cancela uma parcela",
            "quem só consulta vê as contas a pagar e a receber sem nenhum comando"]),
        "liquidacao": ("finance.SettlementsTest", [
            "aPayableLeavesTheCashAndAReceivableEnters", "aRefusalOfTheTreasuryLeavesNothingBehind",
            "theReversalReopensTheTitleAndReturnsTheCash", "aRepeatedSettlementCountsOnce",
            "aLostAnswerIsRepeatedAfterTheBalanceIsGone", "aSettledTitleKeepsItsAmountAndIsNotCancelled",
            "aSettlementOfAnotherTitleDoesNotExist", "settlingNeedsItsOwnPermission", "theLedgersRefuseUpdateAndDelete",
            "aFailureAfterTheCashUndoesEverything", "aReversalReachesAnInactiveAccountAndItsKeyServesOneSettlement"]),
        "liquidacao-em-corrida": ("finance.SettlementRacesTest", [
            "twoSettlementsNeverPassTheBalance", "oneRequestSentTwiceCountsOnce", "aSettlementAndACancellationNeverBothHold",
            "twoReversalsLeaveOne"]),
        "livros-que-batem": ("finance.SettlementsTest", ["theBooksAgree"]),
    },
    "reports": {
        "dre": ("finance.ReportsTest", [
            "theAccrualStatementIsTheExample", "theCashStatementIsTheExample", "aMovedAccountTakesItsPastToTheCurrentGroup",
            "aReportIsOfOneCompany", "onlyWhoOpensTheReportsSeesThem"]),
        "dre-que-bate-com-o-caixa": ("finance.ReportsTest", ["theCashResultIsTheSumOfTheMovements"]),
        "telas-do-dre": ("reports.spec.ts", [
            "confere o DRE de um mês por competência e por caixa, abre um grupo e lê por que um ano foi recusado",
            "no celular, o DRE do ano rola na própria caixa, com o nome da conta à vista",
            "no celular, nenhum valor para com um pedaço embaixo do nome da conta, por maior que seja"]),
        "valores-inteiros-com-outra-letra": ("reports.spec.ts", [
            "com uma fonte mais larga, nenhum valor do DRE nem do fluxo de caixa para cortado, e sempre há um inteiro à vista",
            "com a letra em dobro na tela mais estreita, nenhum valor do DRE nem do fluxo de caixa para cortado, e sempre há um inteiro à vista"]),
        "fluxo-de-caixa": ("finance.CashFlowReportTest", [
            "aPeriodAcrossTodayIsTheExample", "thePastAndTheFutureAreTheExample", "theFlowNeedsTheReportsAndTheBalances",
            "aFlowIsOfOneCompany"]),
        "telas-do-fluxo-de-caixa": ("reports.spec.ts", [
            "confere o fluxo de caixa de um mês que acabou e o do mês corrente, e lê por que um período foi recusado",
            "no celular, o fluxo de caixa mostra o saldo sem rolar, e um valor grande nunca para coberto",
            "quem não vê os saldos lê no fluxo de caixa por que ele não aparece"]),
        "fluxo-que-bate-com-os-saldos": ("finance.CashFlowReportTest", [
            "theRealizedBalanceOfTodayIsTheSumOfTheAccounts", "onePeriodOpensWhereTheOtherClosed"]),
        "painel": ("finance.DashboardReportTest", [
            "theDashboardOfDecemberIsTheExample", "theMonthChangesEverythingButTheOverdueAndTheBalances",
            "eachBlockNeedsThePermissionOfItsModule", "aDashboardIsOfOneCompany"]),
        "telas-do-painel": ("dashboard.spec.ts", [
            "o painel é a primeira tela: confere um mês que acabou, abre o endereço dele e lê por que outro foi recusado",
            "quem não vê os saldos não encontra o bloco deles no painel, e o resto está lá",
            "no celular, o painel cabe na largura, e nenhum valor grande das tabelas para cortado",
            "com a letra em dobro na tela mais estreita, o painel cabe na largura, e nenhum valor grande das tabelas para cortado"]),
        "exemplo-do-lancamento-a-tela": ("example.spec.ts", [
            "o trimestre do exemplo, lançado pela API, dá nos relatórios os números conferidos à mão"]),
        "painel-que-bate-com-o-dre": ("finance.DashboardReportTest", ["theDashboardAgreesWithTheCashStatement"]),
        "relatorio-de-um-instante": ("finance.ReportSnapshotTest", [
            "theIncomeStatementIsOfOneInstant", "theCashFlowIsOfOneInstant", "theDashboardIsOfOneInstant"]),
    },
    # O que vale para a aplicação inteira.
    "shared": {
        "contrato-da-api": ("finance.ResponseContractTest", [
            "theOpenRoutesMatchTheirSchemas", "theAdministrationMatchesItsSchemas", "thePartiesMatchTheirSchemas",
            "theChartMatchesItsSchemas", "theTreasuryMatchesItsSchemas", "theTitlesMatchTheirSchemas",
            "theReportsMatchTheirSchemas"]),
        "atualizacao-do-banco": ("finance.RecentUpgradeTest", [
            "migratesTheRecentInstallationToTheCurrentSchema", "keepsEveryRecordOfTheRecentInstallation",
            "readsEveryCompanyAfterTheUpgrade"]),
        "instalacao-do-zero": ("finance.ServerCollationTest", ["migratesADatabaseCreatedWithTheServerDefaultCollation"]),
        "operacao": ("operations/parties.spec.ts", [
            "leituras e cadastros simultâneos respondem no prazo, e cada leitura traz todo cadastro já confirmado",
            "a parada forçada da API não perde cadastro confirmado, e o reenvio do que ficou sem resposta não duplica",
            "o banco refeito do zero com a cópia volta igual, e o reenvio de um pedido antigo não duplica"]),
        "operacao-das-liquidacoes": ("operations/titles.spec.ts", [
            "com 5.000 lançamentos e 5.000 títulos na base, liquidações e leituras simultâneas respondem no prazo, e os livros batem",
            "a parada forçada da API não perde liquidação confirmada, e o reenvio das que ficaram sem resposta não dobra nenhuma",
            "o banco refeito com a cópia tirada no meio das liquidações volta com os livros batendo, e o reenvio não dobra nenhuma"]),
        "operacao-dos-relatorios": ("operations/reports.spec.ts", [
            "com um ano de 30.000 liquidações e 5.000 títulos em aberto, os relatórios respondem no prazo enquanto outros "
            "liquidam, e batem com os livros"]),
    },
}


def reconcile(root=ROOT):
    """Cada cenário com os testes exigidos e os que não foram aprovados."""
    runs = {}
    for report in all_reports(root):
        for owner, name, outcome in cases(report):
            runs.setdefault((owner.replace("\\", "/"), name.split("(")[0]), set()).add(outcome)
    passed = {test for test, outcomes in runs.items() if summary(outcomes) == PASSED}
    return {scenario: {"required": required, "missing": [name for name in required if (owner, name) not in passed]}
            for scenarios in SCENARIOS.values() for scenario, (owner, required) in scenarios.items()}


def uncovered(root=ROOT):
    """Os contextos do código sem nenhum cenário."""
    return [context for context in contexts(root) if not SCENARIOS.get(context)]


def main():
    if forgotten := uncovered():
        raise SystemExit(f"Contexto sem cenário de aceite em scripts/acceptance.py: {', '.join(forgotten)}")
    report = reconcile()
    (ROOT / "reports/acceptance.json").write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    missing = [f"{scenario}: {name}" for scenario, found in report.items() for name in found["missing"]]
    if missing:
        raise SystemExit("Cenário obrigatório sem teste aprovado\n" + "\n".join(missing))
    print(f"{len(report)} cenários de aceite aprovados")


if __name__ == "__main__":
    main()
