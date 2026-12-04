package com.app.produto.model.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Document(collection = "produtos")
@CompoundIndex(name = "usuario_ativo", def = "{ 'usuarioId': 1, 'ativo': 1 }")
public class Produto {

    @Id
    private String id;

    private String nome;

    private BigDecimal valorBase;

    private Boolean ativo = true;

    @Field(targetType = FieldType.OBJECT_ID)
    private String usuarioId;
}
