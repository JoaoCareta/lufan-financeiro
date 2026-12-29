import { useRef, useState } from "react";
import { ApiError, Status, type ApiClient } from "@finance/shared/api/http";
import { saveDirectoryEntry } from "../api";
import {
  administrationError,
  type DirectoryKind,
  type Person,
  type PersonInput,
  type Profile,
  type ProfileInput,
  type Screen,
} from "../domain/administration";

type DirectoryCommand = {
  kind: DirectoryKind;
  mode: "create" | "edit" | "delete";
  item?: { id: string; revision: number };
  data?: PersonInput | ProfileInput;
};

/**
 * O cadastro que o formulário ou a exclusão abriu, como estava na hora. Os valores e a revisão que vão no envio saem dele, da
 * mesma leitura: uma releitura que chega com o formulário aberto não troca a revisão debaixo dos valores antigos.
 */
type Opened = { person?: Person; profile?: Profile };

/** Campo do formulário que a recusa do servidor cita, pelo texto dela (o `name` do campo). */
const citedFields: [RegExp, string][] = [
  [/\bnome\b/i, "name"],
  [/\blogin\b/i, "login"],
  [/e-mail/i, "email"],
];

/**
 * Campos que o servidor recusou (duplicado, em uso ou inválido), e não o cadastro desatualizado: "Login ou e-mail em uso"
 * marca os dois; a recusa da senha cita o login só para dizer que a senha não pode ser igual a ele.
 */
function refusedFields(error: unknown) {
  const message = error instanceof ApiError && error.refused ? (error.serverMessage ?? "") : "";
  if (/senha/i.test(message)) return ["password"];
  return citedFields.filter(([cites]) => cites.test(message)).map(([, field]) => field);
}

/** A recusa de validação se corrige no formulário; recarregar os cadastros só ajuda no conflito de revisão e afins. */
function correctable(error: unknown, fields: string[]) {
  return fields.length > 0 || (error instanceof ApiError && error.status === Status.BAD_REQUEST);
}

/** O cadastro novo leva a chave de reenvio; a alteração e a exclusão, a revisão que a tela mostrou. */
function commandEntry({ mode, item, data }: DirectoryCommand, createId: string) {
  if (mode === "create") return { id: createId, body: data };
  if (!item) return null;
  const { id, revision } = item;
  return mode === "delete" ? { id, revision } : { id, body: { ...data, revision } };
}

/** Navegação da tela e comandos do diretório; cada comando espera o servidor e relê o diretório. */
export function useAdministration(api: ApiClient, refresh: () => void) {
  const [screen, setScreen] = useState<Screen>("people");
  const [personId, setPersonId] = useState("");
  const [opened, setOpened] = useState<Opened>({});
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [fault, setFault] = useState(false);
  // Campos que o servidor recusou num cadastro: ficam marcados até um deles mudar.
  const [refused, setRefused] = useState<{ kind: DirectoryKind; fields: string[] } | null>(null);
  // A falha que recarregar os cadastros pode resolver (revisão, cadastro sumido, servidor fora); a de validação, não.
  const [reloadable, setReloadable] = useState(false);
  // Chave de reenvio da criação: a mesma até o servidor confirmar, para o reenvio devolver o que ela gravou.
  const createId = useRef(crypto.randomUUID());
  const pending = useRef(false);
  function clear() {
    setFault(false);
    setMessage("");
    setRefused(null);
  }
  function open(next: Screen, item: Opened = {}) {
    if (pending.current) return;
    if (next === "newPerson" || next === "newProfile") createId.current = crypto.randomUUID();
    clear();
    setOpened(item);
    setScreen(next);
  }
  function select(id: string) {
    setPersonId(id);
    clear();
  }
  /** O comando falhou: o aviso, os campos recusados e se recarregar os cadastros ajuda. */
  function refuse(error: unknown, kind: DirectoryKind) {
    const fields = refusedFields(error);
    setFault(true);
    setReloadable(!correctable(error, fields));
    setMessage(administrationError(error, kind));
    setRefused(fields.length ? { kind, fields } : null);
  }
  async function submit(command: DirectoryCommand) {
    const entry = commandEntry(command, createId.current);
    if (pending.current || !entry) return;
    const { kind, mode } = command;
    pending.current = true;
    setBusy(true);
    clear();
    try {
      const saved = await saveDirectoryEntry(api, { kind, mode, ...entry });
      if (mode === "create") createId.current = crypto.randomUUID();
      // Pessoa nova: o servidor escolhe o id; o enviado é só a chave de reenvio.
      if (kind === "people" && mode === "create") setPersonId((saved as { id: string }).id);
      if (kind === "people" && mode === "delete") setPersonId("");
      setMessage(mode === "delete" ? "Exclusão confirmada." : "Alterações confirmadas.");
      setScreen(kind);
      refresh();
    } catch (error) {
      refuse(error, kind);
    } finally {
      pending.current = false;
      setBusy(false);
    }
  }
  /** Os campos de [kind] que o servidor recusou e como avisar que um deles mudou: a marca e a recusa saem. */
  const refusal = (kind: DirectoryKind) => {
    const fields = refused?.kind === kind ? refused.fields : [];
    return {
      fields,
      reason: message,
      edited: (field: string) => {
        if (fields.includes(field)) clear();
      },
    };
  };
  return {
    screen,
    personId,
    setPerson: setPersonId,
    opened,
    busy,
    message,
    fault,
    reloadable: fault && reloadable,
    refusal,
    open,
    select,
    submit,
  };
}

export type Administration = ReturnType<typeof useAdministration>;
