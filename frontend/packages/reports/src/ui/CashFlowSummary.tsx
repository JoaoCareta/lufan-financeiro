import { formatDate } from "@finance/shared/format/dates";
import { minorUnits, money } from "@finance/shared/format/money";
import { Detail } from "@finance/shared/ui/Detail";
import { isPast, type CashFlow, type Period } from "../domain/cashFlow";

const Amount = ({ value }: Readonly<{ value: string }>) => <data value={value}>{money(value)}</data>;

/** O saldo do fim do período. O vencido a receber fica fora dele e, quando há, a tela diz quanto é e quanto o saldo seria com ele. */
export function CashFlowSummary({ flow, period }: Readonly<{ flow: CashFlow; period: Period }>) {
  return (
    <div>
      <p className="flow-balance">
        {isPast(flow, period) ? "Saldo final" : "Saldo previsto"} em{" "}
        <time dateTime={period.until}>{formatDate(period.until)}</time>
        <strong>
          <Amount value={flow.closing} />
        </strong>
      </p>
      {minorUnits(flow.overdueReceivable) !== 0n && (
        <dl className="details flow-late">
          <Detail name="Vencido a receber">
            <Amount value={flow.overdueReceivable} />
          </Detail>
          <Detail name="Saldo se os atrasados pagarem">
            <Amount value={flow.closingIfCollected} />
          </Detail>
        </dl>
      )}
    </div>
  );
}
