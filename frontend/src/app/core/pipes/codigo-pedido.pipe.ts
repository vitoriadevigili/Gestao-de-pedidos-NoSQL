import { Pipe, PipeTransform } from '@angular/core';

const TAMANHO_CODIGO = 6;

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
