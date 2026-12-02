package com.app.pedido.repository;

import org.springframework.data.mongodb.core.query.Criteria;

import java.time.LocalDate;

/**
 * Filtro de pedidos compartilhado pelas consultas de pedido e pelas agregações do dashboard.
 */
public final class PedidoCriteria {

    private PedidoCriteria() {
    }

    /**
     * Pedidos do usuário, filtrando opcionalmente por período (quando as duas datas forem informadas) e por cliente.
     * <pre>
     * { usuarioId: ObjectId("..."), data: { $gte: ..., $lte: ... }, clienteId: ObjectId("...") }
     * </pre>
     * Usa o índice composto { usuarioId: 1, data: -1 }.
     */
    public static Criteria comFiltros(String usuarioId, LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Criteria criteria = Criteria.where("usuarioId").is(usuarioId);

        if (dataInicial != null && dataFinal != null) {
            criteria = criteria.and("data").gte(dataInicial).lte(dataFinal);
        }

        if (clienteId != null) {
            criteria = criteria.and("clienteId").is(clienteId);
        }

        return criteria;
    }
}
