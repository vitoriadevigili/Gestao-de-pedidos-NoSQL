package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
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
     * Usa o índice composto { usuarioId: 1, data: -1 }.
     */
    @Override
    public List<Pedido> buscarComFiltros(String usuarioId, LocalDate dataInicial, LocalDate dataFinal, String clienteId) {
        Criteria criteria = Criteria.where("usuarioId").is(usuarioId);

        if (dataInicial != null && dataFinal != null) {
            criteria = criteria.and("data").gte(dataInicial).lte(dataFinal);
        }

        if (clienteId != null) {
            criteria = criteria.and("clienteId").is(clienteId);
        }

        return mongoTemplate.find(Query.query(criteria), Pedido.class);
    }
}
