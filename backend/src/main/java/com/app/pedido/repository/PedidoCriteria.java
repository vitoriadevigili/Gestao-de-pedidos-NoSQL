package com.app.pedido.repository;

import org.springframework.data.mongodb.core.query.Criteria;

import java.time.LocalDate;

public final class PedidoCriteria {

    private PedidoCriteria() {
    }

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
