package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDate;
import java.util.List;

public class PedidoRepositoryCustomImpl implements PedidoRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    public PedidoRepositoryCustomImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public List<Pedido> buscarComFiltros(String usuarioId, LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Query query = Query.query(PedidoCriteria.comFiltros(usuarioId, dataInicial, dataFinal, clienteId));
        return mongoTemplate.find(query, Pedido.class);
    }
}
