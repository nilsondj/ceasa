package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a GANEMP no sistema legado — empresa/filial (loja, CD, e-commerce).
 * Ver docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md#ganemp
 *
 * <p>Escopo desta primeira versão: dados cadastrais e fiscais da filial. Os parâmetros de
 * shopping/marketplace do legado (GFTP, GLIBMOV, GCOMISSAOL, GPERC*, GENVIA* — concentrados em
 * {@code gan_1.prg} linhas ~15690-16001) foram deliberadamente deixados de fora; não fazem
 * parte do domínio "cadastro" e devem virar um módulo próprio (ex.: "integração-marketplace")
 * quando esse domínio for documentado na Fase 2.
 */
@Entity
@Table(name = "empresa")
@Getter
@Setter
@NoArgsConstructor
public class Empresa {

    @EmbeddedId
    private EmpresaId id;

    @Column(name = "nome", length = 150)
    private String nome;

    @Column(name = "cnpj", length = 18)
    private String cnpj;

    @Column(name = "inscricao_estadual", length = 20)
    private String inscricaoEstadual;

    @Column(name = "inscricao_municipal", length = 20)
    private String inscricaoMunicipal;

    @Column(name = "logradouro", length = 150)
    private String logradouro;

    @Column(name = "numero", length = 20)
    private String numero;

    @Column(name = "complemento", length = 100)
    private String complemento;

    @Column(name = "bairro", length = 100)
    private String bairro;

    /** Descrição de município em texto livre — no legado (GANEMP.GCID) este campo NÃO é uma
     *  FK numérica, ao contrário de Pessoa.cidade. Mantido assim de propósito para fidelidade
     *  ao comportamento documentado; ver observação em data-model/06 (seção GANEMP). */
    @Column(name = "cidade_descricao", length = 120)
    private String cidadeDescricao;

    @Column(name = "uf", length = 2)
    private String uf;

    @Column(name = "cep", length = 8)
    private String cep;

    @Column(name = "codigo_municipio_ibge")
    private Integer codigoMunicipioIbge;

    @Column(name = "telefone", length = 20)
    private String telefone;

    @Column(name = "email", length = 150)
    private String email;

    /** Indica se a filial é um Centro de Distribuição (GANEMP.GFILCD). */
    @Column(name = "centro_distribuicao", nullable = false)
    private boolean centroDistribuicao;

    @Column(name = "estoque_minimo", precision = 14, scale = 2)
    private BigDecimal estoqueMinimo;
}
