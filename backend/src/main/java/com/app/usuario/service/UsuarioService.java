package com.app.usuario.service;

import com.app.auth.security.UsuarioAutenticadoProvider;
import com.app.cliente.repository.ClienteRepository;
import com.app.pedido.repository.PedidoRepository;
import com.app.produto.repository.ProdutoRepository;
import com.app.usuario.model.dto.AtualizarPerfilRequest;
import com.app.usuario.model.entity.Usuario;
import com.app.usuario.repository.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;


@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final UsuarioAutenticadoProvider usuarioAutenticadoProvider;
    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            UsuarioAutenticadoProvider usuarioAutenticadoProvider,
            PedidoRepository pedidoRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository
    ) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.usuarioAutenticadoProvider = usuarioAutenticadoProvider;
        this.pedidoRepository = pedidoRepository;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
    }

    public Usuario buscarPerfil() {
        return usuarioAutenticadoProvider.obterUsuarioAutenticado();
    }

    public Usuario atualizarPerfil(AtualizarPerfilRequest request) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();

        if (request.nome() != null) usuario.setNome(request.nome());

        if (request.email() != null && !request.email().equalsIgnoreCase(usuario.getEmail())) {
            if (usuarioRepository.existsByEmail(request.email())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail já cadastrado");
            }
            usuario.setEmail(request.email());
        }

        if (request.novaSenha() != null) {
            if (request.senhaAtual() == null || !passwordEncoder.matches(request.senhaAtual(), usuario.getSenha())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Senha atual incorreta");
            }
            usuario.setSenha(passwordEncoder.encode(request.novaSenha()));
        }

        return usuarioRepository.save(usuario);
    }

    /**
     * Sem chaves estrangeiras nem CASCADE no MongoDB, a exclusão em cascata é feita aqui.
     * Mexe em quatro coleções, por isso roda numa transação (MongoTransactionManager + replica set):
     * ou tudo é apagado, ou nada é.
     */
    @Transactional
    public void excluirConta() {
        String usuarioId = usuarioAutenticadoProvider.obterUsuarioAutenticado().getId();

        // Os itens estão embutidos nos pedidos e os endereços nos clientes: saem junto
        pedidoRepository.deleteAllByUsuarioId(usuarioId);
        clienteRepository.deleteAllByUsuarioId(usuarioId);
        produtoRepository.deleteAllByUsuarioId(usuarioId);
        usuarioRepository.deleteById(usuarioId);
    }

}
