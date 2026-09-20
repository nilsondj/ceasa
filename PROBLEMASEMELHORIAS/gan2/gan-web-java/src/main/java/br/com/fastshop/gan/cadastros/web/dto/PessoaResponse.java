package br.com.fastshop.gan.cadastros.web.dto;

import br.com.fastshop.gan.cadastros.domain.Pessoa;
import br.com.fastshop.gan.cadastros.domain.StatusCadastro;
import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PessoaResponse(
        String codigo,
        String nome,
        String cpfCnpj,
        TipoPessoa tipoPessoa,
        String logradouro,
        String numero,
        String bairro,
        String cep,
        String cidadeNome,
        BigDecimal limiteCredito,
        StatusCadastro statusCadastro,
        String motivoBloqueio,
        LocalDate dataCadastro
) {
    public static PessoaResponse de(Pessoa pessoa) {
        return new PessoaResponse(
                pessoa.getCodigo(),
                pessoa.getNome(),
                pessoa.getCpfCnpj(),
                pessoa.getTipoPessoa(),
                pessoa.getLogradouro(),
                pessoa.getNumero(),
                pessoa.getBairro(),
                pessoa.getCep(),
                pessoa.getCidade() != null ? pessoa.getCidade().getNome() : null,
                pessoa.getLimiteCredito(),
                pessoa.getStatusCadastro(),
                pessoa.getMotivoBloqueio(),
                pessoa.getDataCadastro()
        );
    }
}
