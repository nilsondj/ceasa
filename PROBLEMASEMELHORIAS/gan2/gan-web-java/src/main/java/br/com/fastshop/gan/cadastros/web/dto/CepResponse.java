package br.com.fastshop.gan.cadastros.web.dto;

import br.com.fastshop.gan.cadastros.domain.CepEndereco;

public record CepResponse(
        String cep,
        String logradouro,
        String bairro,
        String cidade,
        String uf
) {
    public static CepResponse de(CepEndereco endereco) {
        return new CepResponse(
                endereco.getCep(),
                endereco.getLogradouro(),
                endereco.getBairro(),
                endereco.getCidadeNome(),
                endereco.getUf()
        );
    }
}
