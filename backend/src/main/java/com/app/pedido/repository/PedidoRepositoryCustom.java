package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;

import java.time.LocalDate;
import java.util.List;

/**
 * Consultas de pedido com filtros dinâmicos (substitui a antiga PedidoSpecification do JPA).
 */
public interface PedidoRepositoryCustom {

    /**
     * Busca os pedidos do usuário, filtrando opcionalmente por período (quando as duas datas forem informadas)
     * e por cliente.
     */
    List<Pedido> buscarComFiltros(String usuarioId, LocalDate dataInicial, LocalDate dataFinal, String clienteId);
}
