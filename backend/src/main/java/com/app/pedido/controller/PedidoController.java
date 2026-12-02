package com.app.pedido.controller;

import com.app.pedido.model.dto.AtualizarPedidoRequest;
import com.app.pedido.model.dto.CriarPedidoRequest;
import com.app.pedido.model.dto.ItemPedidoResponse;
import com.app.pedido.model.dto.PedidoResponse;
import com.app.pedido.model.entity.Pedido;
import com.app.pedido.service.PedidoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/pedidos")
public class PedidoController {

    private final PedidoService pedidoService;

    public PedidoController(PedidoService pedidoService) {
        this.pedidoService = pedidoService;
    }

    @GetMapping
    public ResponseEntity<List<PedidoResponse>> listarTodos() {
        List<Pedido> pedidoList = pedidoService.listarTodos();
        return ResponseEntity.ok(toResponseList(pedidoList));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PedidoResponse> buscarPorId(@PathVariable String id) {
        Pedido pedido = pedidoService.buscarPorId(id);
        return ResponseEntity.ok(toResponse(pedido));
    }

    @PostMapping
    public ResponseEntity<PedidoResponse> criar(@RequestBody @Valid CriarPedidoRequest pedido) {
        Pedido pedidoNovo = pedidoService.salvar(pedido);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(pedidoNovo));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PedidoResponse> atualizar(
            @PathVariable String id,
            @RequestBody @Valid AtualizarPedidoRequest pedido
    ) {
        Pedido atualizado = pedidoService.atualizar(id, pedido);
        return ResponseEntity.ok(toResponse(atualizado));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletar(@PathVariable String id) {
        pedidoService.deletar(id);
        return ResponseEntity.noContent().build();
    }

    private PedidoResponse toResponse(Pedido pedido) {
        return toResponseList(List.of(pedido)).getFirst();
    }

    /**
     * O pedido guarda só o clienteId: os nomes dos clientes são buscados de uma vez (uma consulta para a lista toda).
     */
    private List<PedidoResponse> toResponseList(List<Pedido> pedidoList) {
        Map<String, String> nomesClientes = pedidoService.buscarNomesClientes(pedidoList);
        return pedidoList.stream()
                .map(pedido -> toResponse(pedido, nomesClientes.get(pedido.getClienteId())))
                .toList();
    }

    private PedidoResponse toResponse(Pedido pedido, String nomeCliente) {
        List<ItemPedidoResponse> itemResponseList = pedido.getItens().stream()
                .map(item -> new ItemPedidoResponse(
                        item.getProdutoId(),
                        item.getNomeProduto(),
                        item.getQuantidade(),
                        item.getValorUnitario()
                ))
                .toList();

        return new PedidoResponse(
                pedido.getId(),
                pedido.getData(),
                pedido.getValorTotal(),
                pedido.getClienteId(),
                nomeCliente,
                itemResponseList
        );
    }
}
