import { Detail } from "@finance/shared/ui/Detail";
import type { Dashboard } from "../domain/dashboard";
import { Amount } from "./Amount";

/** Os números do mês e o vencido, cada conjunto com o seu nome: o que vence no mês e o vencido não se somam. */
export const DashboardFigures = ({ dashboard }: Readonly<{ dashboard: Dashboard }>) => (
  <div className="dashboard-figures">
    <section>
      <h3>Passou pelo caixa no mês</h3>
      <dl className="details">
        <Detail name="Recebido">
          <Amount value={dashboard.received} />
        </Detail>
        <Detail name="Pago">
          <Amount value={dashboard.paid} />
        </Detail>
        <Detail name="Resultado">
          <Amount value={dashboard.result} />
        </Detail>
      </dl>
    </section>
    <section>
      <h3>Em aberto no mês</h3>
      <dl className="details">
        <Detail name="A receber no mês">
          <Amount value={dashboard.receivable} />
        </Detail>
        <Detail name="A pagar no mês">
          <Amount value={dashboard.payable} />
        </Detail>
      </dl>
      <p>O que falta receber e pagar dos títulos que vencem no mês.</p>
    </section>
    <section>
      <h3>Vencido até hoje</h3>
      <dl className="details">
        <Detail name="Vencido a receber">
          <Amount value={dashboard.overdueReceivable} />
        </Detail>
        <Detail name="Vencido a pagar">
          <Amount value={dashboard.overduePayable} />
        </Detail>
      </dl>
      <p>
        De qualquer mês: não muda com o mês escolhido. O título que vence no mês e já passou do dia está também em “Em
        aberto no mês”, e por isso os dois não se somam.
      </p>
    </section>
  </div>
);
