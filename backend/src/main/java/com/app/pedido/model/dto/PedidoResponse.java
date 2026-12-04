package com.app.pedido.model.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PedidoResponse(
        String id,
        LocalDate data,
        BigDecimal valorTotal,
        String clienteId,
        String nomeCliente,
        List<ItemPedidoResponse> itens
) {
}
