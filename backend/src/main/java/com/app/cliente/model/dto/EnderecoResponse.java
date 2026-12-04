package com.app.cliente.model.dto;

public record EnderecoResponse (
        String rua,
        Integer numero,
        String bairro,
        String cidade,
        String estado,
        String cep
) {
}
