export interface ItemPedido {
  produtoId: string;
  nomeProduto: string;
  quantidade: number;
  valorUnitario: number;
}

export interface Pedido {
  id: string;
  data: string;
  valorTotal: number;
  clienteId: string;
  nomeCliente: string;
  itens: ItemPedido[];
}

export interface ItemPedidoRequest {
  produtoId: string;
  valorUnitario: number;
  quantidade: number;
}

export interface CriarPedidoRequest {
  clienteId: string;
  data: string;
  itens: ItemPedidoRequest[];
}

export interface AtualizarPedidoRequest {
  itens: ItemPedidoRequest[];
}
