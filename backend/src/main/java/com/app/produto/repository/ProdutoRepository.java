package com.app.produto.repository;

import com.app.produto.model.entity.Produto;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ProdutoRepository extends MongoRepository<Produto, String> {
    // db.produtos.find({ usuarioId })
    List<Produto> findAllByUsuarioId(String usuarioId);

    // db.produtos.findOne({ usuarioId, _id })
    Optional<Produto> findByUsuarioIdAndId(String usuarioId, String id);

    // db.produtos.find({ usuarioId, ativo: true })
    List<Produto> findAllByUsuarioIdAndAtivoIsTrue(String usuarioId);

    // db.produtos.deleteMany({ usuarioId })
    void deleteAllByUsuarioId(String usuarioId);
}
