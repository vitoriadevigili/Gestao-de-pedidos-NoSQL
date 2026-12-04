package com.app.dashboard.repository;

import com.app.dashboard.model.dto.ProdutoMaisVendidoResponse;
import com.app.dashboard.model.dto.UltimoPedidoResponse;
import com.app.pedido.model.entity.Pedido;
import com.app.pedido.repository.PedidoCriteria;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.ArrayOperators;
import org.springframework.data.mongodb.core.aggregation.DateOperators;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.data.mongodb.core.aggregation.Aggregation.group;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.limit;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.lookup;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.match;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.project;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.sort;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.unwind;

@Repository
public class DashboardRepository {

    private final MongoTemplate mongoTemplate;

    public DashboardRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public record ResumoPeriodo(BigDecimal faturamento, long pedidos, long clientes) {
    }

    public ResumoPeriodo resumirPeriodo(String usuarioId, LocalDate inicio, LocalDate fim, String clienteId) {
        Aggregation aggregation = Aggregation.newAggregation(
                match(filtro(usuarioId, inicio, fim, clienteId)),
                group()
                        .sum("valorTotal").as("faturamento")
                        .count().as("pedidos")
                        .addToSet("clienteId").as("clientes"),
                project("faturamento", "pedidos")
                        .and(ArrayOperators.Size.lengthOfArray("clientes")).as("clientes")
        );

        Document resultado = executar(aggregation).stream().findFirst().orElse(null);
        if (resultado == null) {
            return new ResumoPeriodo(BigDecimal.ZERO, 0, 0);
        }

        return new ResumoPeriodo(
                paraBigDecimal(resultado.get("faturamento")),
                resultado.get("pedidos", Number.class).longValue(),
                resultado.get("clientes", Number.class).longValue()
        );
    }

    public Map<String, BigDecimal> faturamentoPorPeriodo(
            String usuarioId, LocalDate inicio, LocalDate fim, String clienteId, boolean agruparPorMes
    ) {
        String formato = agruparPorMes ? "%Y-%m" : "%Y-%m-%d";

        Aggregation aggregation = Aggregation.newAggregation(
                match(filtro(usuarioId, inicio, fim, clienteId)),
                project("valorTotal")
                        .and(DateOperators.DateToString.dateOf("data").toString(formato)).as("periodo"),
                group("periodo").sum("valorTotal").as("faturamento")
        );

        Map<String, BigDecimal> faturamentoPorPeriodo = new LinkedHashMap<>();
        for (Document documento : executar(aggregation)) {
            faturamentoPorPeriodo.put(documento.getString("_id"), paraBigDecimal(documento.get("faturamento")));
        }
        return faturamentoPorPeriodo;
    }

    public List<UltimoPedidoResponse> ultimosPedidos(
            String usuarioId, LocalDate inicio, LocalDate fim, String clienteId, int quantidade
    ) {
        Aggregation aggregation = Aggregation.newAggregation(
                match(filtro(usuarioId, inicio, fim, clienteId)),
                sort(Sort.by(Sort.Direction.DESC, "data", "_id")),
                limit(quantidade),
                lookup("clientes", "clienteId", "_id", "cliente"),
                unwind("cliente", true),
                project("data", "valorTotal").and("cliente.nome").as("nomeCliente")
        );

        return executar(aggregation).stream()
                .map(documento -> new UltimoPedidoResponse(
                        documento.getObjectId("_id").toHexString(),
                        documento.getString("nomeCliente"),
                        paraLocalDate(documento.getDate("data")),
                        paraBigDecimal(documento.get("valorTotal"))
                ))
                .toList();
    }

    public List<ProdutoMaisVendidoResponse> produtosMaisVendidos(
            String usuarioId, LocalDate inicio, LocalDate fim, String clienteId, int quantidade
    ) {
        Aggregation aggregation = Aggregation.newAggregation(
                match(filtro(usuarioId, inicio, fim, clienteId)),
                unwind("itens"),
                group("itens.produtoId")
                        .sum("itens.quantidade").as("quantidade")
                        .last("itens.nomeProduto").as("nomeProduto"),
                sort(Sort.by(Sort.Order.desc("quantidade"), Sort.Order.asc("nomeProduto"))),
                limit(quantidade),
                lookup("produtos", "_id", "_id", "produto")
        );

        return executar(aggregation).stream()
                .map(documento -> new ProdutoMaisVendidoResponse(
                        nomeAtualDoProduto(documento),
                        documento.get("quantidade", Number.class).longValue()
                ))
                .toList();
    }

    private Criteria filtro(String usuarioId, LocalDate inicio, LocalDate fim, String clienteId) {
        return PedidoCriteria.comFiltros(usuarioId, inicio, fim, clienteId);
    }

    private List<Document> executar(Aggregation aggregation) {
        return mongoTemplate.aggregate(aggregation, Pedido.class, Document.class).getMappedResults();
    }

    private String nomeAtualDoProduto(Document documento) {
        List<Document> produto = documento.getList("produto", Document.class);
        if (produto != null && !produto.isEmpty() && produto.getFirst().getString("nome") != null) {
            return produto.getFirst().getString("nome");
        }
        return documento.getString("nomeProduto");
    }

    private static BigDecimal paraBigDecimal(Object valor) {
        if (valor instanceof Decimal128 decimal) {
            return decimal.bigDecimalValue();
        }
        if (valor instanceof Number numero) {
            return new BigDecimal(numero.toString());
        }
        return BigDecimal.ZERO;
    }

    private static LocalDate paraLocalDate(Date data) {
        return data.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
    }
}
