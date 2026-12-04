export interface Produto {
  id: string;
  nome: string;
  valorBase: number;
  ativo: boolean;
}

export type ProdutoRequest = Omit<Produto, 'id'>;
