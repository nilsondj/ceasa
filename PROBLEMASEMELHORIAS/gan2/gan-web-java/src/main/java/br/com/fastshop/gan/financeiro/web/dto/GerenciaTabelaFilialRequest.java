package br.com.fastshop.gan.financeiro.web.dto;

import jakarta.validation.constraints.NotBlank;

public record GerenciaTabelaFilialRequest(@NotBlank String tabela, @NotBlank String filial, boolean ativo) {
}
