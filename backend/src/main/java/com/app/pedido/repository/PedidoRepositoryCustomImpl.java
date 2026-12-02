package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDate;
import java.util.List;

/**
 * Implementação das consultas customizadas de pedido.
 * O Spring Data encontra esta classe pelo nome (interface + "Impl") e a combina com o PedidoRepository.
 */
public class PedidoRepositoryCustomImpl implements PedidoRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    public PedidoRepositoryCustomImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Equivalente no mongosh:
     * <pre>
     * db.pedidos.find({
     *   usuarioId: ObjectId("..."),
     *   data: { $gte: ISODate(dataInicial), $lte: ISODate(dataFinal) },  // opcional
     *   clienteId: ObjectId("...")                                       // opcional
     * })
     * </pre>
     */
    @Override
    public List<Pedido> buscarComFiltros(String usuarioId, LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Query query = Query.query(PedidoCriteria.comFiltros(usuarioId, dataInicial, dataFinal, clienteId));
        return mongoTemplate.find(query, Pedido.class);
    }
}
