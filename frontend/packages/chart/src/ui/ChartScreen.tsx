import { useRef, useState } from "react";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import type { Route } from "@finance/shared/navigation/routes";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, usePermission } from "@finance/shared/session/CompanySession";
import { Feedback } from "@finance/shared/ui/Feedback";
import { ReadError } from "@finance/shared/ui/ReadError";
import { natureOptions, type Chart, type ChartBranch } from "../domain/chart";
import { CHART_PATH } from "../queries";
import { AccountForm } from "./AccountForm";
import { GroupCard } from "./GroupCard";
import { GroupForm } from "./GroupForm";

type ChartRoute = Extract<Route, { page: "chart" }>;
/** [form] é o formulário aberto: o do registro [id] ou, sem ele, o de um novo. Quem não grava vê só a consulta. */
type Props = Pick<ChartRoute, "form" | "id">;

/** O plano de contas: a lista por natureza e grupo e os formulários, cada um no próprio endereço. */
export function ChartScreen({ form, id }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const opened = usePermission("chart.write") ? form : undefined;
  // Aqui, e não na lista: quem volta do formulário a encontra como a deixou.
  const [inactive, setInactive] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  // O aviso é da lista em que o comando terminou: abrir um formulário o apaga, e começar outro comando também.
  if (notice !== null && opened) setNotice(null);
  const close = () => navigate({ page: "chart" }, true);
  return (
    <div className="stack" onSubmit={() => setNotice(null)}>
      {notice !== null && <Feedback>{notice}</Feedback>}
      <ChartPage
        // Cada tela lê o plano de agora.
        key={`${opened}/${id}`}
        form={opened}
        id={id}
        inactive={inactive}
        setInactive={setInactive}
        saved={setNotice}
        close={close}
      />
    </div>
  );
}

type ListOptions = { inactive: boolean; setInactive: (inactive: boolean) => void; saved: (text: string) => void };

function ChartPage({ form, id, close, saved, ...list }: Readonly<Props & ListOptions & { close: () => void }>) {
  const read = useRead<Chart>(useApi(), CHART_PATH);
  const { value } = read;
  const page = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui, onde o plano novo vai aparecer. */
  const reload = () => {
    read.reload();
    page.current?.focus();
  };
  const branches = value === null || value === "error" ? null : value.groups;
  return (
    <div className="stack" tabIndex={-1} ref={page}>
      {value === "error" && <ReadError message="Plano de contas indisponível." retry={reload} />}
      {branches && !form && (
        <ChartList
          branches={branches}
          {...list}
          saved={(text) => {
            saved(text);
            read.refresh();
          }}
          reload={reload}
        />
      )}
      {branches && form && (
        <ChartForm
          form={form}
          id={id}
          branches={branches}
          saved={(text) => {
            saved(text);
            close();
          }}
          cancel={close}
          reload={reload}
        />
      )}
      <ChartStatus reading={value === null} none={branches?.length === 0 && !form} />
    </div>
  );
}

/** Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */
function ChartStatus({ reading, none }: Readonly<{ reading: boolean; none: boolean }>) {
  const writes = usePermission("chart.write");
  return (
    <div role="status" className={none ? "empty" : undefined}>
      {reading && <p>Consultando o plano de contas…</p>}
      {none && <p>Nenhum grupo cadastrado.{writes && " Use “Cadastrar grupo” para criar o primeiro."}</p>}
    </div>
  );
}

type FormProps = {
  form: "group" | "account";
  id?: string;
  branches: ChartBranch[];
  saved: (text: string) => void;
  cancel: () => void;
  reload: () => void;
};

function ChartForm({ form, id, branches, ...actions }: Readonly<FormProps>) {
  const group = branches.find((branch) => branch.group.id === id)?.group;
  const account = branches.flatMap(({ accounts }) => accounts).find((other) => other.id === id);
  if (id !== undefined && !(form === "group" ? group : account))
    return (
      <>
        <ReadError
          message={form === "group" ? "Grupo não encontrado." : "Conta não encontrada."}
          retry={actions.reload}
        />
        <RouteLink to={{ page: "chart" }}>Voltar ao plano de contas</RouteLink>
      </>
    );
  return form === "group" ? (
    <GroupForm group={group} {...actions} />
  ) : (
    <AccountForm branches={branches} account={account} {...actions} />
  );
}

type ListProps = ListOptions & { branches: ChartBranch[]; reload: () => void };

function ChartList({ branches, inactive, setInactive, ...outcome }: Readonly<ListProps>) {
  const { navigate } = useCompanySession();
  const writes = usePermission("chart.write");
  return (
    <>
      {writes && (
        <div className="row">
          <button type="button" className="primary" onClick={() => navigate({ page: "chart", form: "group" })}>
            Cadastrar grupo
          </button>
          {branches.some(({ group }) => group.active) && (
            <button type="button" onClick={() => navigate({ page: "chart", form: "account" })}>
              Cadastrar conta
            </button>
          )}
        </div>
      )}
      {branches.length > 0 && (
        <>
          <div className="checks">
            <label>
              <input type="checkbox" checked={inactive} onChange={(e) => setInactive(e.target.checked)} />
              Mostrar inativos
            </label>
          </div>
          {natureOptions.map(({ value, label }) => (
            <NatureGroups
              key={value}
              label={label}
              branches={branches.filter(({ group }) => group.nature === value)}
              inactive={inactive}
              {...outcome}
            />
          ))}
        </>
      )}
    </>
  );
}

type NatureProps = Omit<ListProps, "setInactive"> & { label: string };

function NatureGroups({ label, branches, inactive, ...outcome }: Readonly<NatureProps>) {
  const shown = branches.filter(({ group }) => inactive || group.active);
  return (
    <div className="stack">
      <h2>{label}</h2>
      {shown.length === 0 && <p>{branches.length > 0 ? "Só há grupos inativos." : "Nenhum grupo cadastrado."}</p>}
      {shown.map((branch) => (
        <GroupCard key={branch.group.id} branch={branch} inactive={inactive} {...outcome} />
      ))}
    </div>
  );
}
