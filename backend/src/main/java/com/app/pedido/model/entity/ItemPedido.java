package com.app.pedido.model.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
public class ItemPedido {

    @Field(targetType = FieldType.OBJECT_ID)
    private String produtoId;

    private String nomeProduto;

    private Integer quantidade;

    private BigDecimal valorUnitario;

    public BigDecimal calcularValorTotal(){
        return valorUnitario.multiply(BigDecimal.valueOf(quantidade));
    }
}
