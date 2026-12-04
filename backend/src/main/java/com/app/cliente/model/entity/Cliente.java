package com.app.cliente.model.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

@Getter
@Setter
@NoArgsConstructor
@Document(collection = "clientes")
@CompoundIndex(name = "usuario_ativo", def = "{ 'usuarioId': 1, 'ativo': 1 }")
public class Cliente {

    @Id
    private String id;

    private String nome;

    private String cnpj;

    private String telefone;

    private String email;

    private Boolean exigeNotaFiscal = false;

    private Boolean ativo = true;

    private Endereco endereco;

    @Field(targetType = FieldType.OBJECT_ID)
    private String usuarioId;

    public boolean estaInativo(){
        return !this.ativo;
    }
}
