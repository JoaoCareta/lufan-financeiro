import { useRef, useState } from "react";
import { ApiError } from "@finance/shared/api/http";
import { settlementCash } from "@finance/shared/domain/settlementCash";
import { todayIn } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { useApi, usePermission, useTimeZone } from "@finance/shared/session/CompanySession";
import { EntryForm } from "@finance/shared/ui/EntryForm";
import { ReadError } from "@finance/shared/ui/ReadError";
import { StatusLine } from "@finance/shared/ui/StatusLine";
import { useFinancialAccountOptions } from "@finance/treasury";
import { settleTitle } from "../commands";
import { methodOptions, type PaymentMethod } from "../domain/settlement";
import { ALREADY_SETTLED, kinds, missingReads, type Title, type TitleDetails, type TitleKind } from "../domain/title";
import { titlePath } from "../queries";
import { MissingReads } from "./MissingReads";

/** A recusa do principal acima do saldo: outra liquidação pode ter baixado o título depois de a tela o ler. */
const PRINCIPAL_REFUSED = /^Informe o principal/;

type Props = {
  kind: TitleKind;
  title: Title;
  saved: (text: string, details: TitleDetails, fault?: boolean) => void;
  cancel: () => void;
};

/** A liquidação de um título, inteira ou em parte, para quem consulta também as contas da Tesouraria. */
export function SettlementForm(props: Readonly<Props>) {
  const text = missingReads("liquidar", usePermission("treasury.open") ? [] : ["a Tesouraria"]);
  return text ? <MissingReads text={text} cancel={props.cancel} /> : <SettlementEntry {...props} />;
}

function SettlementEntry({ kind, title, saved, cancel }: Readonly<Props>) {
  const api = useApi();
  const today = todayIn(useTimeZone());
  const { options, failed, reload } = useFinancialAccountOptions();
  const [balance, setBalance] = useState(title.balance);
  const shown = useRef<HTMLParagraphElement>(null);
  /**
   * Lê o título de agora e mostra o saldo dele. O já liquidado volta como resposta, porque o formulário não teria saída; para
   * quem já saiu, continua uma recusa, que é o que avisa em outra tela.
   */
  const readAgain = async (refusal: unknown) => {
    if (!(refusal instanceof ApiError) || !PRINCIPAL_REFUSED.test(refusal.serverMessage ?? "")) throw refusal;
    const now = await api<TitleDetails>(titlePath(kind, title.id)).catch(() => null);
    if (now?.title.status === "settled" && shown.current) return { details: now, late: true };
    if (now) setBalance(now.title.balance);
    throw refusal;
  };
  const extra = { kind: "money", optional: true } as const;
  return (
    <>
      {failed && <ReadError message="Contas da Tesouraria indisponíveis." retry={reload} />}
      {options?.length === 0 && <p>Não há conta ativa na Tesouraria.</p>}
      {title.status !== "cancelled" && (
        <p ref={shown}>
          Saldo do título: <data value={balance}>{money(balance)}</data>
        </p>
      )}
      <EntryForm
        command={"settle-title/" + title.id}
        title={"Liquidar: " + title.description}
        label="Liquidar"
        fields={[
          // Antes da conta: a recusa da data também traz o nome dela.
          { name: "date", label: "Data", kind: "date", defaultValue: today, cited: /^A data|^Informe uma data/ },
          { name: "accountId", label: "Conta", options: options ?? [], cited: /^A conta|^Escolha uma conta/ },
          { name: "method", label: "Meio de pagamento", options: methodOptions, cited: /^Meio/ },
          {
            name: "principal",
            label: "Principal",
            kind: "money",
            min: "0.01",
            // O cancelado só chega aqui para reenviar: não se sugere pagar o que já não é devido.
            defaultValue: title.status === "cancelled" ? "" : title.balance,
            cited: PRINCIPAL_REFUSED,
          },
          { name: "interest", label: "Juros", ...extra, cited: /^Informe juros/ },
          { name: "fine", label: "Multa", ...extra },
          { name: "discount", label: "Desconto", ...extra, cited: /^O desconto/ },
        ]}
        preview={({ principal, interest, fine, discount }) => {
          const cash = settlementCash({ principal, interest, fine, discount });
          return <StatusLine>{cash && `${kinds[kind].cash} ${money(cash)}`}</StatusLine>;
        }}
        submit={(requestId, { interest, fine, discount, method, ...values }) =>
          settleTitle(api, kind, title.id, {
            ...values,
            // A lista só tem os meios do contrato.
            method: method as PaymentMethod,
            interest: interest || "0",
            fine: fine || "0",
            discount: discount || "0",
            requestId,
          }).then((details) => ({ details, late: false }), readAgain)
        }
        confirmed={({ details, late }) => saved(late ? ALREADY_SETTLED : "Liquidação registrada.", details, late)}
        cancel={cancel}
        reload={cancel}
      />
    </>
  );
}
