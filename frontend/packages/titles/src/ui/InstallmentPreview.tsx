import type { installmentPreview } from "@finance/shared/domain/installments";
import { formatDate } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";

/** As parcelas que o lançamento vai gerar. A única repete os campos, e não aparece. */
export function InstallmentPreview({ parts }: Readonly<{ parts: ReturnType<typeof installmentPreview> }>) {
  if (!parts || parts.length === 1) return null;
  return (
    <div className="table-scroll" role="region" aria-label="Prévia das parcelas" tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th scope="col">Parcela</th>
            <th scope="col">Vencimento</th>
            <th scope="col" className="amount">
              Valor
            </th>
          </tr>
        </thead>
        <tbody>
          {parts.map(({ dueDate, amount }, index) => (
            <tr key={dueDate}>
              <td>{`${index + 1} de ${parts.length}`}</td>
              <td>{formatDate(dueDate)}</td>
              <td className="amount">{money(amount)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
