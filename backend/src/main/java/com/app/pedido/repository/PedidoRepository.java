package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends MongoRepository<Pedido, String>, PedidoRepositoryCustom {
    List<Pedido> findAllByUsuarioId(String usuarioId);

    Optional<Pedido> findByUsuarioIdAndId(String usuarioId, String id);

    boolean existsByClienteId(String clienteId);

    boolean existsByItensProdutoId(String produtoId);

    void deleteAllByUsuarioId(String usuarioId);
}
