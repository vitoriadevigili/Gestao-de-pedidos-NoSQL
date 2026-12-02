package com.app.pedido.model.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Pedido com seus itens embutidos: o pedido é o agregado e os itens não existem sozinhos.
 */
@Getter
@Setter
@NoArgsConstructor
@Document(collection = "pedidos")
@CompoundIndexes({
        @CompoundIndex(name = "usuario_data", def = "{ 'usuarioId': 1, 'data': -1 }"),
        @CompoundIndex(name = "itens_produto", def = "{ 'itens.produtoId': 1 }")
})
public class Pedido {

    @Id
    private String id;

    private LocalDate data;

    private BigDecimal valorTotal = BigDecimal.ZERO;

    @Indexed
    @Field(targetType = FieldType.OBJECT_ID)
    private String clienteId;

    @Field(targetType = FieldType.OBJECT_ID)
    private String usuarioId;

    private List<ItemPedido> itens = new ArrayList<>();
}
