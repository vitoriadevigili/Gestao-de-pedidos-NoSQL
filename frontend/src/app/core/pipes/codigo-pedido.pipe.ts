import { Pipe, PipeTransform } from '@angular/core';

const TAMANHO_CODIGO = 6;

/**
 * Exibe um código curto para o pedido a partir do id do MongoDB (ObjectId, 24 caracteres hexadecimais).
 * Usa os 6 últimos caracteres, que correspondem ao contador incremental do ObjectId.
 * Ex.: "6b0f6bd4ab0aa1980b060b1b" -> "060B1B". Apenas para exibição: a navegação e a API usam o id completo.
 */
@Pipe({
  name: 'codigoPedido',
  standalone: true,
})
export class CodigoPedidoPipe implements PipeTransform {
  public transform(id: string | null | undefined): string {
    if (!id) {
      return '';
    }

    return id.slice(-TAMANHO_CODIGO).toUpperCase();
  }
}
