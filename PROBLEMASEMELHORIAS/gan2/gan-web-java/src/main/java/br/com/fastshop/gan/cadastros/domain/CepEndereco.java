package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a SCADDNE no sistema legado — base DNE (Diretório Nacional de Endereços) dos
 * Correios, usada para completar/validar endereço a partir do CEP.
 * Ver docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md#scaddne e
 * docs-claude/business-rules/01c-endereco-cep-dne.md.
 *
 * <p><b>Importante (herdado da Fase 2):</b> no legado, "CEP válido" significa apenas "existe
 * nesta tabela" — não há validação algorítmica de dígito verificador de CEP (CEPs brasileiros
 * não têm DV). A criação automática de cidade quando o CEP não é encontrado (extensão de 2026,
 * demanda DMND0002095) NÃO foi replicada aqui por padrão — ver
 * {@code gan.cadastro.criar-cidade-automaticamente-via-correios} em application.yml e a ressalva
 * correspondente no índice da Fase 2.
 */
@Entity
@Table(name = "cep_endereco")
@Getter
@Setter
@NoArgsConstructor
public class CepEndereco {

    /** CEP sem hífen, 8 dígitos. Chave primária (SCADDNE.CEP, ordem 1 no legado). */
    @Id
    @Column(name = "cep", nullable = false, length = 8)
    private String cep;

    @Column(name = "tipo_logradouro", length = 30)
    private String tipoLogradouro;

    @Column(name = "logradouro", length = 150)
    private String logradouro;

    @Column(name = "complemento", length = 100)
    private String complemento;

    @Column(name = "bairro", length = 100)
    private String bairro;

    /** Nome da cidade tal como consta na base dos Correios (texto livre — pode divergir do
     *  nome cadastrado em {@link Cidade}; ver observação sobre homônimos em UFs diferentes
     *  em docs-claude/business-rules/01c-endereco-cep-dne.md). */
    @Column(name = "cidade_nome", length = 120)
    private String cidadeNome;

    @Column(name = "uf", length = 2)
    private String uf;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cidade_codigo")
    private Cidade cidade;
}
