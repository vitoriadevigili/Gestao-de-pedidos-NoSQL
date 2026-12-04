package com.app.pedido.repository;

import com.app.pedido.model.entity.Pedido;

import java.time.LocalDate;
import java.util.List;

public interface PedidoRepositoryCustom {

    List<Pedido> buscarComFiltros(String usuarioId, LocalDate dataInicial, LocalDate dataFinal, String clienteId);
}
