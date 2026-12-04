package com.app.produto.repository;

import com.app.produto.model.entity.Produto;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ProdutoRepository extends MongoRepository<Produto, String> {
    List<Produto> findAllByUsuarioId(String usuarioId);

    Optional<Produto> findByUsuarioIdAndId(String usuarioId, String id);

    List<Produto> findAllByUsuarioIdAndAtivoIsTrue(String usuarioId);

    void deleteAllByUsuarioId(String usuarioId);
}
