package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends MongoRepository<Pedido, String>, PedidoRepositoryCustom {
    // db.pedidos.find({ usuarioId })
    List<Pedido> findAllByUsuarioId(String usuarioId);

    // db.pedidos.findOne({ usuarioId, _id }): já traz os itens embutidos
    Optional<Pedido> findByUsuarioIdAndId(String usuarioId, String id);

    // db.pedidos.countDocuments({ clienteId }, { limit: 1 }) > 0
    boolean existsByClienteId(String clienteId);

    // db.pedidos.countDocuments({ "itens.produtoId": produtoId }, { limit: 1 }) > 0
    // Substitui ProdutoPedidoRepository.existsByProdutoId
    boolean existsByItensProdutoId(String produtoId);

    // db.pedidos.deleteMany({ usuarioId }): os itens são removidos junto
    void deleteAllByUsuarioId(String usuarioId);
}
