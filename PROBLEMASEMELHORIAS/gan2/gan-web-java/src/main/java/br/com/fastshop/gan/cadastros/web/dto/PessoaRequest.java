package br.com.fastshop.gan.cadastros.web.dto;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.cadastros.validation.CpfCnpj;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PessoaRequest(
        @NotBlank String codigo,
        @NotBlank String nome,
        String nomeReduzido,
        @NotBlank @CpfCnpj String cpfCnpj,
        @NotNull TipoPessoa tipoPessoa,
        String inscricaoEstadual,
        String inscricaoMunicipal,
        String logradouro,
        String numero,
        String complemento,
        String bairro,
        String cep,
        String telefone,
        String celular,
        String email
) {
}
