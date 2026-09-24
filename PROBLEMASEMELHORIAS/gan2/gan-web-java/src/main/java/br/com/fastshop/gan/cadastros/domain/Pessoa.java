package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a SCADGER no sistema legado — cadastro geral de pessoas (cliente, fornecedor ou
 * transportadora, todos na mesma tabela; o "papel" é definido pelo módulo que consulta, não por
 * um campo de tipo explícito — ver observação na Fase 1).
 * Ver docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md#scadger e
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md.
 *
 * <p>Escopo desta primeira versão: SCADGER tinha ~90 campos no legado (endereços de cobrança e
 * entrega redundantes, dezenas de flags de integração SAP/site/e-commerce pouco documentados).
 * Esta entidade traz o subconjunto necessário para as regras de negócio já documentadas
 * (cadastro, validação, bloqueio de crédito). Os endereços de cobrança/entrega alternativos
 * (SCADGERE) e os e-mails/contatos adicionais (SCADGERC) ficam para uma próxima iteração — ver
 * README.md deste projeto.
 */
@Entity
@Table(name = "pessoa")
@Getter
@Setter
@NoArgsConstructor
public class Pessoa {

    /** Código do cliente/fornecedor/transportadora (SCADGER.RCOD, ordem 1 no legado). */
    @Id
    @Column(name = "codigo", nullable = false, length = 20)
    private String codigo;

    @Column(name = "nome", nullable = false, length = 150)
    private String nome;

    @Column(name = "nome_reduzido", length = 60)
    private String nomeReduzido;

    /** CPF ou CNPJ, apenas dígitos. Ver validation/CpfCnpjValidator — o legado só conferia
     *  formato/tamanho, sem checar dígito verificador (docs-claude/business-rules/01a...). */
    @Column(name = "cpf_cnpj", nullable = false, length = 14)
    private String cpfCnpj;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_pessoa", nullable = false, length = 10)
    private TipoPessoa tipoPessoa;

    @Column(name = "inscricao_estadual", length = 20)
    private String inscricaoEstadual;

    /** {@code SCADGER->RME} — {@code true} quando PJ está marcada como isenta/não contribuinte de
     *  ICMS; usado por {@code IsContribuinteService} (módulo Fiscal Saída). */
    @Column(name = "isento_icms", nullable = false)
    private boolean isentoIcms;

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

    @Column(name = "cep", length = 8)
    private String cep;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cidade_codigo")
    private Cidade cidade;

    @Column(name = "telefone", length = 20)
    private String telefone;

    @Column(name = "celular", length = 20)
    private String celular;

    @Column(name = "email", length = 150)
    private String email;

    /** Limite de crédito (SCADGER.RLIMCRED). Precisão não confirmada no legado — usando
     *  (14,2) por convenção monetária do restante do sistema; confirmar com o time financeiro
     *  antes de migrar dados reais. */
    @Column(name = "limite_credito", precision = 14, scale = 2)
    private BigDecimal limiteCredito;

    /** Estado consolidado de bloqueio — ver {@link StatusCadastro} para o porquê de substituir
     *  os quatro mecanismos originais do legado por um único campo. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status_cadastro", nullable = false, length = 40)
    private StatusCadastro statusCadastro = StatusCadastro.ATIVO;

    /** Detalhe legível do motivo de bloqueio (livre; usado nas mensagens de erro/alerta da
     *  API, equivalente às mensagens literais do legado documentadas na Fase 2). */
    @Column(name = "motivo_bloqueio", length = 250)
    private String motivoBloqueio;

    /** Código do vendedor vinculado ao cadastro (SCADGER.RVEND, FK textual para Usuario). */
    @Column(name = "vendedor_codigo", length = 20)
    private String vendedorCodigo;

    @Column(name = "data_cadastro", nullable = false)
    private LocalDate dataCadastro;

    @Column(name = "data_aprovacao")
    private LocalDate dataAprovacao;

    /** Data de nascimento — apenas pessoa física. */
    @Column(name = "data_nascimento")
    private LocalDate dataNascimento;

    @Column(name = "usuario_cadastro", length = 20)
    private String usuarioCadastro;

    @Version
    @Column(name = "versao")
    private Long versao;
}
