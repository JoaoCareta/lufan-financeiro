import { money } from "@finance/shared/format/money";

/** Um valor fora de tabela, com o símbolo do real. */
export const Amount = ({ value }: Readonly<{ value: string }>) => <data value={value}>{money(value)}</data>;
