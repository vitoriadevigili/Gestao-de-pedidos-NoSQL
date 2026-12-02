package com.app.pedido.service;

import com.app.auth.security.UsuarioAutenticadoProvider;
import com.app.cliente.model.entity.Cliente;
import com.app.cliente.repository.ClienteRepository;
import com.app.pedido.model.dto.AtualizarPedidoRequest;
import com.app.pedido.model.dto.CriarPedidoRequest;
import com.app.pedido.model.dto.ItemPedidoRequest;
import com.app.pedido.model.entity.ItemPedido;
import com.app.pedido.model.entity.Pedido;
import com.app.pedido.repository.PedidoRepository;
import com.app.produto.model.entity.Produto;
import com.app.produto.repository.ProdutoRepository;
import com.app.usuario.model.entity.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PedidoService {

    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioAutenticadoProvider usuarioAutenticadoProvider;

    public PedidoService(
            PedidoRepository pedidoRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository,
            UsuarioAutenticadoProvider usuarioAutenticadoProvider
    ) {
        this.pedidoRepository = pedidoRepository;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioAutenticadoProvider = usuarioAutenticadoProvider;
    }

    public List<Pedido> listarTodos() {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();
        return pedidoRepository.findAllByUsuarioId(usuario.getId());
    }

    public Pedido buscarPorId(String id) {
        return encontrarPedido(id);
    }

    /**
     * Monta o pedido completo (com os itens embutidos) em memória e grava com um único insert.
     * Por ser um único documento, a gravação já é atômica e não precisa de transação.
     */
    public Pedido salvar(CriarPedidoRequest request) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();

        Cliente cliente = clienteRepository.findByUsuarioIdAndId(usuario.getId(), request.clienteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente não encontrado"));

        if (cliente.estaInativo())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cliente está inativo");

        validarItensDuplicados(request.itens());

        Pedido pedido = new Pedido();
        pedido.setData(request.data());
        pedido.setClienteId(cliente.getId());
        pedido.setUsuarioId(usuario.getId());

        for (ItemPedidoRequest itemRequest : request.itens()) {
            Produto produto = encontrarProduto(usuario, itemRequest.produtoId());
            ItemPedido item = new ItemPedido();
            preencherItem(item, produto, itemRequest);
            pedido.getItens().add(item);
        }

        pedido.setValorTotal(calcularValorTotalPedido(pedido.getItens()));
        return pedidoRepository.save(pedido);
    }

    /**
     * Atualiza (ou inclui) os itens informados dentro do próprio documento do pedido e recalcula o total.
     * Itens que não vierem na requisição são mantidos, como na versão relacional.
     */
    public Pedido atualizar(String id, AtualizarPedidoRequest request) {
        Pedido pedido = encontrarPedido(id);
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();

        if (request.itens() != null && !request.itens().isEmpty()) {
            validarItensDuplicados(request.itens());

            for (ItemPedidoRequest itemRequest : request.itens()) {
                Produto produto = encontrarProduto(usuario, itemRequest.produtoId());

                ItemPedido item = pedido.getItens().stream()
                        .filter(existente -> existente.getProdutoId().equals(produto.getId()))
                        .findFirst()
                        .orElseGet(() -> {
                            ItemPedido novo = new ItemPedido();
                            pedido.getItens().add(novo);
                            return novo;
                        });

                preencherItem(item, produto, itemRequest);
            }

            pedido.setValorTotal(calcularValorTotalPedido(pedido.getItens()));
        }

        return pedidoRepository.save(pedido);
    }

    /**
     * Remove o pedido: os itens estão embutidos e saem junto, num único delete.
     */
    public void deletar(String id) {
        Pedido pedido = encontrarPedido(id);
        pedidoRepository.delete(pedido);
    }

    /**
     * Busca, com uma única consulta, o nome dos clientes dos pedidos informados (clienteId → nome).
     * Equivalente a: db.clientes.find({ _id: { $in: [...] } })
     */
    public Map<String, String> buscarNomesClientes(List<Pedido> pedidos) {
        List<String> clienteIds = pedidos.stream()
                .map(Pedido::getClienteId)
                .distinct()
                .toList();

        return clienteRepository.findAllById(clienteIds).stream()
                .collect(Collectors.toMap(Cliente::getId, Cliente::getNome));
    }

    private void preencherItem(ItemPedido item, Produto produto, ItemPedidoRequest itemRequest) {
        item.setProdutoId(produto.getId());
        item.setNomeProduto(produto.getNome());
        item.setQuantidade(itemRequest.quantidade());
        item.setValorUnitario(itemRequest.valorUnitario());
    }

    private BigDecimal calcularValorTotalPedido(List<ItemPedido> itens) {
        return itens.stream()
                .map(ItemPedido::calcularValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void validarItensDuplicados(List<ItemPedidoRequest> itens) {
        if (existeItemDuplicado(itens)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Existem produtos duplicados no pedido. Não é permitido incluir o mesmo produto mais de uma vez");
        }
    }

    private boolean existeItemDuplicado(List<ItemPedidoRequest> itens) {
        long produtosDistintos = itens.stream().map(ItemPedidoRequest::produtoId).distinct().count();
        return produtosDistintos < itens.size();
    }

    private Produto encontrarProduto(Usuario usuario, String produtoId) {
        return produtoRepository.findByUsuarioIdAndId(usuario.getId(), produtoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Produto não encontrado"));
    }

    private Pedido encontrarPedido(String id) {
        Usuario usuario = usuarioAutenticadoProvider.obterUsuarioAutenticado();
        return pedidoRepository.findByUsuarioIdAndId(usuario.getId(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido não encontrado"));
    }
}
