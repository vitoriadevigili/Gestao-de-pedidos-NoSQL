package com.app.cliente.repository;

import com.app.cliente.model.entity.Cliente;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends MongoRepository<Cliente, String> {
    // db.clientes.find({ usuarioId })
    List<Cliente> findAllByUsuarioId(String usuarioId);

    // db.clientes.findOne({ usuarioId, _id })
    Optional<Cliente> findByUsuarioIdAndId(String usuarioId, String id);

    // db.clientes.find({ usuarioId, ativo: true })
    List<Cliente> findAllByUsuarioIdAndAtivoIsTrue(String usuarioId);

    // db.clientes.deleteMany({ usuarioId }): o endereço está embutido e é removido junto
    void deleteAllByUsuarioId(String usuarioId);
}
