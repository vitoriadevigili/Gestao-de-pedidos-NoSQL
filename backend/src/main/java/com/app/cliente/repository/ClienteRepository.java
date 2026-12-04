package com.app.cliente.repository;

import com.app.cliente.model.entity.Cliente;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends MongoRepository<Cliente, String> {
    List<Cliente> findAllByUsuarioId(String usuarioId);

    Optional<Cliente> findByUsuarioIdAndId(String usuarioId, String id);

    List<Cliente> findAllByUsuarioIdAndAtivoIsTrue(String usuarioId);

    void deleteAllByUsuarioId(String usuarioId);
}
