package com.app.usuario.repository;

import com.app.usuario.model.entity.Usuario;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface UsuarioRepository extends MongoRepository<Usuario, String> {
    // db.usuarios.findOne({ email })
    Optional<Usuario> findByEmail(String email);

    // db.usuarios.countDocuments({ email }, { limit: 1 }) > 0
    boolean existsByEmail(String email);
}
