import { useRef } from "react";
import { formatDate, formatMonth } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession } from "@finance/shared/session/CompanySession";
import { Detail } from "@finance/shared/ui/Detail";
import { ReadError } from "@finance/shared/ui/ReadError";
import { StatusLine } from "@finance/shared/ui/StatusLine";
import {
  accountText,
  balanceText,
  installmentText,
  isPartlySettled,
  kinds,
  statusText,
  type Title,
  type TitleDetails,
  type TitleInstallment,
  type TitleKind,
} from "../domain/title";
import { titlePath } from "../queries";
import { CancellationForm } from "./CancellationForm";
import { ReversalForm } from "./ReversalForm";
import { SettlementForm } from "./SettlementForm";
import { SettlementHistory } from "./SettlementHistory";
import { TitleForm } from "./TitleForm";
import type { TitlesRoute } from "./TitlesScreen";
import { useTitleRights } from "./useTitleRights";

type Outcome = { saved: (text: string, details: TitleDetails, fault?: boolean) => void; close: () => void };
type Props = Outcome & {
  kind: TitleKind;
  titleId: string;
  /** O formulário aberto no lugar da ficha. */
  form: TitlesRoute["form"];
  settlementId?: string;
};

/** Um título: a ficha ou o formulário aberto dele. */
export function TitleRecord({ kind, titleId, form, ...rest }: Readonly<Props>) {
  const read = useRead<TitleDetails>(useApi(), titlePath(kind, titleId));
  const { value, refusal } = read;
  const record = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui, onde a ficha nova vai aparecer. */
  const reload = () => {
    read.reload();
    record.current?.focus();
  };
  return (
    <div className="stack" tabIndex={-1} ref={record}>
      {value === null && <StatusLine>Consultando o título…</StatusLine>}
      {value === "error" && (
        <>
          <BackToList kind={kind} />
          <ReadError message={refusal ?? "Título indisponível."} retry={reload} />
        </>
      )}
      {value !== null && value !== "error" && (
        <Opened kind={kind} details={value} form={form} reload={reload} {...rest} />
      )}
    </div>
  );
}

const BackToList = ({ kind }: { kind: TitleKind }) => (
  <p>
    <RouteLink to={{ page: kinds[kind].page }}>Voltar à lista</RouteLink>
  </p>
);

type OpenedProps = Omit<Props, "titleId"> & { details: TitleDetails; reload: () => void };

/**
 * O formulário abre mesmo que o título já não o aceite: o envio que ficou sem resposta pode ter sido gravado, e é nele que se
 * reenvia. Só a edição do cancelado não abre, porque o servidor nunca a confirma.
 */
function Opened({ kind, details, form, settlementId, saved, close, reload }: Readonly<OpenedProps>) {
  const { title, settlements } = details;
  const common = { kind, title, saved, cancel: close };
  const settlement = settlements.find(({ id }) => id === settlementId);
  const sheet = (
    <>
      <BackToList kind={kind} />
      <Sheet kind={kind} title={title} />
      {title.installments > 1 && <Installments kind={kind} current={title} titles={details.installments} />}
      <SettlementHistory kind={kind} titleId={title.id} settlements={settlements} />
    </>
  );
  if (form === "cancellation") return <CancellationForm {...common} />;
  if (form === "title" && title.status !== "cancelled") return <TitleForm {...common} reload={reload} />;
  if (form === "settlement") return <SettlementForm {...common} />;
  if (form === "reversal" && settlement) return <ReversalForm {...common} settlement={settlement} />;
  return sheet;
}

type SheetProps = { kind: TitleKind; title: Title };

function Sheet({ kind, title }: Readonly<SheetProps>) {
  return (
    <section>
      <h2>{title.description}</h2>
      <dl className="details">
        <Detail name="Situação">{statusText(title)}</Detail>
        <Detail name="Vencimento">{formatDate(title.dueDate)}</Detail>
        <Detail name="Valor">{money(title.amount)}</Detail>
        <Detail name="Saldo">{balanceText(title)}</Detail>
        <Detail name={kinds[kind].party}>{title.party?.name}</Detail>
        <Detail name="Conta do plano">{accountText(title.account)}</Detail>
        <Detail name="Parcela">{installmentText(title)}</Detail>
        <Detail name="Competência">{formatMonth(title.competence)}</Detail>
        <Detail name="Documento">{title.document}</Detail>
        <Detail name="Observação">{title.note}</Detail>
        {title.cancellation !== null && <Detail name="Motivo do cancelamento">{title.cancellation}</Detail>}
      </dl>
      {title.status !== "cancelled" && <Commands kind={kind} title={title} />}
    </section>
  );
}

/** Os comandos que o título aceita agora, para quem pode. */
function Commands({ kind, title }: Readonly<SheetProps>) {
  const { navigate } = useCompanySession();
  const { writes, settles } = useTitleRights(kind);
  const { page } = kinds[kind];
  const settled = isPartlySettled(title);
  const open = (form: TitlesRoute["form"]) => navigate({ page, titleId: title.id, form });
  return (
    <>
      <div className="row">
        {settles && title.status === "open" && (
          <button type="button" className="primary" onClick={() => open("settlement")}>
            Liquidar
          </button>
        )}
        {writes && (
          <button type="button" onClick={() => open("title")}>
            Editar título
          </button>
        )}
        {writes && !settled && (
          <button type="button" onClick={() => open("cancellation")}>
            Cancelar título
          </button>
        )}
      </div>
      {writes && settled && <p>Para mudar o valor ou cancelar o título, estorne antes as liquidações.</p>}
    </>
  );
}

type SiblingProps = { kind: TitleKind; current: Title };

/** As parcelas do mesmo lançamento, cada uma com o caminho para a ficha dela. */
function Installments({ kind, current, titles }: Readonly<SiblingProps & { titles: TitleInstallment[] }>) {
  return (
    <>
      <h2>Parcelas</h2>
      <div className="table-scroll" role="region" aria-label="Parcelas" tabIndex={0}>
        <table>
          <thead>
            <tr>
              <th scope="col">Parcela</th>
              <th scope="col">Vencimento</th>
              <th scope="col">Situação</th>
              <th scope="col" className="amount">
                Valor
              </th>
              <th scope="col" className="amount">
                Saldo
              </th>
            </tr>
          </thead>
          <tbody>
            {titles.map((title) => (
              <tr key={title.id} aria-current={title.id === current.id || undefined}>
                <td>
                  <InstallmentLink kind={kind} current={current} {...title} />
                </td>
                <td className="nowrap">{formatDate(title.dueDate)}</td>
                <td className={title.overdue ? "overdue" : undefined}>{statusText(title)}</td>
                <td className="amount">{money(title.amount)}</td>
                <td className="amount">{balanceText(title)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

function InstallmentLink({ kind, current, id, installment }: Readonly<TitleInstallment & SiblingProps>) {
  const text = installmentText({ installment, installments: current.installments });
  if (id === current.id) return <>{text} (esta)</>;
  return <RouteLink to={{ page: kinds[kind].page, titleId: id }}>{text}</RouteLink>;
}
