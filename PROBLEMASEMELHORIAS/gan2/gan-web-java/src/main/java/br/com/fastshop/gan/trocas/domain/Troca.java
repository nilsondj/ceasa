package br.com.fastshop.gan.trocas.domain;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FTROCAS} no legado — cabeçalho da "Ficha de Troca/Devolução/
 * Cancelamento", o registro mestre de todo o processo de pós-venda. Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#ftrocas e
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md.
 *
 * <p>Escopo desta primeira versão: a NF de origem é referenciada por chave bruta
 * ({@link #nfOrigemNumero}/{@link #nfOrigemSerie}/{@link #nfOrigemFilial}), não por FK —
 * o módulo Fiscal Saída (FRSAID) ainda não foi implementado nesta reescrita (ver
 * gan-web-java/README.md). O mesmo vale para {@link #codigoCliente} (ainda sem FK para
 * {@code Pessoa}, já implementada no módulo Cadastros, mas fora do escopo desta primeira
 * integração entre módulos).
 */
@Entity
@Table(name = "troca")
@Getter
@Setter
@NoArgsConstructor
public class Troca {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "empresa_codigo", referencedColumnName = "codigo"),
            @JoinColumn(name = "empresa_filial", referencedColumnName = "filial")
    })
    private Empresa empresa;

    @Column(name = "nf_origem_numero", nullable = false, length = 10)
    private String nfOrigemNumero;

    @Column(name = "nf_origem_serie", nullable = false, length = 4)
    private String nfOrigemSerie;

    @Column(name = "nf_origem_filial", nullable = false, length = 6)
    private String nfOrigemFilial;

    private LocalDate nfOrigemDataEmissao;

    /** SDTSAI no legado — data de saída/expedição (2º critério de {@code diasbase}). */
    private LocalDate nfOrigemDataExpedicao;

    /** SDTEE no legado — data de entrega efetiva ao cliente (1º critério de {@code diasbase}). */
    private LocalDate nfOrigemDataEntrega;

    /** {@code STIPDOC} da NF de venda original — resolvida pelo chamador na abertura da ficha
     *  (a mesma limitação de "chave bruta, não FK" documentada para os campos {@code nfOrigem*}
     *  acima se aplica). Usada por {@code MapeamentoTipoDocumentoDevolucaoService} para derivar
     *  o tipo de documento da NF de devolução. */
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento_origem", length = 4)
    private TipoDocumentoFiscal tipoDocumentoOrigem;

    /** Referência solta (não {@code @ManyToOne}, mesmo padrão de {@link #nfOrigemNumero}) para a
     *  {@code NotaFiscalEntrada} gerada por {@code EmissaoFiscalDevolucaoService} — preenchida só
     *  depois de uma emissão bem-sucedida pela rota NF Série 2. */
    @Column(name = "nota_fiscal_entrada_id")
    private Long notaFiscalEntradaId;

    @Column(name = "codigo_cliente", length = 10)
    private String codigoCliente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoFicha tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private SubtipoTroca subtipo;

    /** RMOTIVO — código bruto do motivo (tabela aberta {@code FTROCAS_MT}, não modelada nesta
     *  primeira versão; ver {@code RegraElegibilidadeService} para os códigos com regra própria). */
    @Column(name = "motivo_codigo")
    private Integer motivoCodigo;

    /** ROCOR — código bruto da ocorrência (tabela aberta {@code FC_OCORR}). */
    @Column(name = "ocorrencia_codigo", length = 4)
    private String ocorrenciaCodigo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusFicha status = StatusFicha.EM_PROCESSO;

    /** RFLAGDET — motivo textual do bloqueio, quando {@link #status} é {@link StatusFicha#BLOQUEADA}. */
    @Column(name = "motivo_bloqueio", length = 250)
    private String motivoBloqueio;

    @Embedded
    private AvaliacaoProduto avaliacao = new AvaliacaoProduto();

    /** RDOASAC — autorização do fabricante (DOA/SAC) para a troca. */
    @Column(name = "autorizacao_fabricante", nullable = false)
    private boolean autorizacaoFabricante;

    @Column(name = "protocolo_autorizacao_fabricante", length = 40)
    private String protocoloAutorizacaoFabricante;

    /** RCT_VR — valor de crédito/desconto efetivamente devolvido ao cliente. */
    @Column(name = "valor_credito", precision = 14, scale = 2)
    private BigDecimal valorCredito;

    /** RCT_DESC — justificativa obrigatória quando {@link #valorCredito} fica mais de R$ 2,00
     *  abaixo do piso calculado por {@code TaxaAdministrativaService}. */
    @Column(name = "justificativa_valor_credito", length = 250)
    private String justificativaValorCredito;

    @Column(name = "aprovado_por", length = 30)
    private String aprovadoPor;

    @Column(name = "data_aprovacao")
    private LocalDateTime dataAprovacao;

    /** RPROC — marcador definitivo de processo finalizado; uma vez {@code true}, a ficha não
     *  aceita mais alterações (ver {@code cancela_orm.prg:124}, "Ficha informada ja esta
     *  efetivada!"). */
    @Column(name = "processo_finalizado", nullable = false)
    private boolean processoFinalizado;

    /** Nota fiscal FBA (Fulfillment by Amazon) — cancelamento sempre bloqueado
     *  (DMND0002177, trocas.prg:3804-3807). */
    @Column(name = "nota_fiscal_fba", nullable = false)
    private boolean notaFiscalFba;

    @Column(length = 10)
    private String vendedor;

    @Column(name = "data_abertura", nullable = false)
    private LocalDateTime dataAbertura;

    @Column(name = "data_ultima_alteracao")
    private LocalDateTime dataUltimaAlteracao;

    @OneToMany(mappedBy = "troca", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<TrocaItem> itens = new ArrayList<>();

    @OneToMany(mappedBy = "troca", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<NumeroSerieTroca> numerosSerie = new ArrayList<>();

    @Version
    @Column(name = "versao")
    private Long versao;
}
