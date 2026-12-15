/** A palavra no singular para 1 e no plural para o resto, para quem formata o número à parte: `pessoa`, `pessoas`. */
export const pluralOf = (count: number, one: string, many: string) => (count === 1 ? one : many);

/** Número seguido da palavra no singular ou no plural: `1 pessoa`, `0 pessoas`. */
export const counted = (count: number, one: string, many: string) => count + " " + pluralOf(count, one, many);
